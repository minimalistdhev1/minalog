package com.example.security

import android.util.Base64
import com.example.audio.AudioStorageHelper
import com.example.data.local.AudioAttachmentDao
import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.JournalDao
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.ProtectedRecordEntity
import com.example.data.local.SecurityDao
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ProtectedContentSecurityManager(
  private val securityDao: SecurityDao,
  private val journalDao: JournalDao,
  private val keystoreBackend: KeystoreBackend = AndroidKeystoreBackend(),
  private val clockMs: () -> Long = { System.currentTimeMillis() },
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val kdfDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val audioAttachmentDao: AudioAttachmentDao? = null,
) {

  private val mutex = Mutex()
  private val activeDeks = ConcurrentHashMap<String, ByteArray>()
  private val authenticatedSessionKeys = ConcurrentHashMap.newKeySet<String>()

  private val _unlockedKeys = MutableStateFlow<Set<String>>(emptySet())
  val unlockedKeys: StateFlow<Set<String>> = _unlockedKeys.asStateFlow()

  private val _authenticatedKeys = MutableStateFlow<Set<String>>(emptySet())
  val authenticatedKeys: StateFlow<Set<String>> = _authenticatedKeys.asStateFlow()

  private val _authGateDepth = MutableStateFlow(0)
  private val _windowSecureRequired = MutableStateFlow(false)
  val windowSecureRequired: StateFlow<Boolean> = _windowSecureRequired.asStateFlow()

  fun recordKey(scope: ProtectedScope, targetId: Long): String = "${scope.name}:$targetId"

  fun biometricAlias(scope: ProtectedScope, targetId: Long): String =
    "mandms_bio_${scope.name.lowercase()}_$targetId"

  fun deviceCredentialAlias(scope: ProtectedScope, targetId: Long): String =
    "mandms_devcred_${scope.name.lowercase()}_$targetId"

  fun isItemUnlocked(scope: ProtectedScope, targetId: Long): Boolean =
    activeDeks.containsKey(recordKey(scope, targetId))

  fun isItemAuthenticatedInSession(scope: ProtectedScope, targetId: Long): Boolean =
    authenticatedSessionKeys.contains(recordKey(scope, targetId))

  fun pushSensitiveAuthScreen() {
    _authGateDepth.value = _authGateDepth.value + 1
    refreshWindowSecureFlag()
  }

  fun popSensitiveAuthScreen() {
    _authGateDepth.value = (_authGateDepth.value - 1).coerceAtLeast(0)
    refreshWindowSecureFlag()
  }

  fun lockItem(scope: ProtectedScope, targetId: Long) {
    val key = recordKey(scope, targetId)
    activeDeks.remove(key)?.fill(0)
    authenticatedSessionKeys.remove(key)
    _unlockedKeys.value = activeDeks.keys.toSet()
    _authenticatedKeys.value = authenticatedSessionKeys.toSet()
    refreshWindowSecureFlag()
  }

  fun lockAll() {
    activeDeks.values.forEach { it.fill(0) }
    activeDeks.clear()
    authenticatedSessionKeys.clear()
    _unlockedKeys.value = emptySet()
    _authenticatedKeys.value = emptySet()
    refreshWindowSecureFlag()
  }

  private fun storeActiveDek(
    scope: ProtectedScope,
    targetId: Long,
    dek: ByteArray,
    markAuthenticated: Boolean = false,
  ) {
    val key = recordKey(scope, targetId)
    activeDeks.put(key, dek.copyOf())?.fill(0)
    if (markAuthenticated) {
      authenticatedSessionKeys.add(key)
    } else {
      authenticatedSessionKeys.remove(key)
    }
    _unlockedKeys.value = activeDeks.keys.toSet()
    _authenticatedKeys.value = authenticatedSessionKeys.toSet()
    refreshWindowSecureFlag()
  }

  private fun refreshWindowSecureFlag() {
    _windowSecureRequired.value = activeDeks.isNotEmpty() || _authGateDepth.value > 0
  }

  suspend fun getStatus(scope: ProtectedScope, targetId: Long): ItemSecurityStatus =
    withContext(ioDispatcher) {
      val key = recordKey(scope, targetId)
      val record = securityDao.getRecord(key)
      if (record == null) {
        ItemSecurityStatus(
          isProtected = false,
          isUnlockedInSession = isItemUnlocked(scope, targetId),
        )
      } else {
        val now = clockMs()
        val remaining = (record.lockoutUntilEpochMs - now).coerceAtLeast(0L)
        val recoveryRemaining = (record.recoveryLockoutUntilEpochMs - now).coerceAtLeast(0L)
        ItemSecurityStatus(
          isProtected = true,
          authMethod = PrimaryAuthMethod.fromStoredName(record.authMethod),
          biometricEnabled = record.biometricEnabled,
          hardwareBackedReported = record.hardwareBackedReported,
          failedAttempts = record.failedAttempts,
          lockoutRemainingMs = remaining,
          isUnlockedInSession = isItemUnlocked(scope, targetId),
          recoveryCodeEnabled =
            record.recoveryEnabled &&
              !record.recoveryWrappedDekBase64.isNullOrBlank() &&
              !record.recoverySaltBase64.isNullOrBlank(),
          deviceCredentialEnabled =
            record.deviceCredentialEnabled &&
              !record.deviceCredentialWrappedDekBase64.isNullOrBlank() &&
              !record.deviceCredentialKeyAlias.isNullOrBlank(),
          recoveryFailedAttempts = record.recoveryFailedAttempts,
          recoveryLockoutRemainingMs = recoveryRemaining,
        )
      }
    }

  suspend fun getAllProtectedOverviews(): List<ProtectedItemOverview> =
    withContext(ioDispatcher) {
      securityDao.getAllRecords().mapNotNull { rec ->
        val scope = runCatching { ProtectedScope.valueOf(rec.scope) }.getOrNull() ?: return@mapNotNull null
        ProtectedItemOverview(
          scope = scope,
          targetId = rec.targetId,
          authMethod = PrimaryAuthMethod.fromStoredName(rec.authMethod),
          biometricEnabled = rec.biometricEnabled,
          deviceCredentialEnabled =
            rec.deviceCredentialEnabled && !rec.deviceCredentialWrappedDekBase64.isNullOrBlank(),
          recoveryCodeEnabled =
            rec.recoveryEnabled && !rec.recoveryWrappedDekBase64.isNullOrBlank(),
          isUnlockedInSession = isItemUnlocked(scope, rec.targetId),
        )
      }
    }

  suspend fun protectNote(
    noteId: Long,
    method: PrimaryAuthMethod,
    rawCredential: String,
    biometricEnrolledCipher: Cipher? = null,
    hardwareBackedBiometric: Boolean = false,
    recoveryCode: String? = null,
    deviceCredentialEnrolledCipher: Cipher? = null,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val validationError = CredentialValidator.validate(method, rawCredential)
          require(validationError == null) { validationError ?: "Invalid credential." }

          val existing =
            securityDao.getNoteById(noteId)
              ?: throw IllegalStateException("Note $noteId no longer exists.")
          check(!existing.isDailyAffirmation) {
            "Daily affirmations cannot be protected."
          }

          val key = recordKey(ProtectedScope.NOTE, noteId)
          val dek = CryptoEngine.generateDek()
          try {
            val encTitle =
              CryptoEngine.encryptString(
                dek,
                existing.title,
                CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "title"),
              )
            val encContent =
              CryptoEngine.encryptString(
                dek,
                existing.content,
                CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "content"),
              )

            // Mandatory round-trip decrypt check before modifying DB
            val checkTitle =
              CryptoEngine.decryptString(
                dek,
                encTitle,
                CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "title"),
              )
            val checkContent =
              CryptoEngine.decryptString(
                dek,
                encContent,
                CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "content"),
              )
            check(checkTitle == existing.title && checkContent == existing.content) {
              "Pre-commit decryption verification failed."
            }

            val record =
              createProtectedRecord(
                scope = ProtectedScope.NOTE,
                targetId = noteId,
                method = method,
                rawCredential = rawCredential,
                dek = dek,
                biometricEnrolledCipher = biometricEnrolledCipher,
                hardwareBackedBiometric = hardwareBackedBiometric,
                recoveryCode = recoveryCode,
                deviceCredentialEnrolledCipher = deviceCredentialEnrolledCipher,
              )

            // Verify credential & recovery wrap round-trip before commit
            verifyWrappedDek(record, method, rawCredential, dek)
            if (!recoveryCode.isNullOrBlank()) {
              verifyRecoveryWrappedDek(record, recoveryCode, dek)
            }

            val existingAudio =
              audioAttachmentDao
                ?.getForParentOnce(AudioAttachmentEntity.SCOPE_NOTE, noteId)
                .orEmpty()
            val stagedFiles = mutableListOf<Pair<File?, File>>()
            val now = clockMs()
            val encryptedAudio =
              try {
                existingAudio.map { att ->
                  encryptExistingAudioAttachment(
                    scope = ProtectedScope.NOTE,
                    targetId = noteId,
                    dek = dek,
                    attachment = att,
                    now = now,
                    stagedFilesOut = stagedFiles,
                  )
                }
              } catch (e: Exception) {
                stagedFiles.forEach { (_, newFile) -> AudioStorageHelper.secureDeleteFile(newFile) }
                throw e
              }

            val encryptedNote =
              existing.copy(
                title = "",
                content = "",
                isDailyAffirmation = false,
                isProtected = true,
                encryptedTitle = encTitle,
                encryptedContent = encContent,
                encryptionVersion = CryptoEngine.CURRENT_ENCRYPTION_VERSION,
                updatedAt = now,
              )
            try {
              securityDao.commitProtectedNote(encryptedNote, record, encryptedAudio)
            } catch (e: Exception) {
              stagedFiles.forEach { (_, newFile) -> AudioStorageHelper.secureDeleteFile(newFile) }
              throw e
            }
            stagedFiles.forEach { (oldFile, _) -> AudioStorageHelper.secureDeleteFile(oldFile) }
            storeActiveDek(ProtectedScope.NOTE, noteId, dek, markAuthenticated = true)
            if (biometricEnrolledCipher == null) {
              keystoreBackend.deleteKey(biometricAlias(ProtectedScope.NOTE, noteId))
            }
            if (deviceCredentialEnrolledCipher == null) {
              keystoreBackend.deleteKey(deviceCredentialAlias(ProtectedScope.NOTE, noteId))
            }
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun protectJournal(
    journalId: Long,
    method: PrimaryAuthMethod,
    rawCredential: String,
    biometricEnrolledCipher: Cipher? = null,
    hardwareBackedBiometric: Boolean = false,
    recoveryCode: String? = null,
    deviceCredentialEnrolledCipher: Cipher? = null,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val validationError = CredentialValidator.validate(method, rawCredential)
          require(validationError == null) { validationError ?: "Invalid credential." }

          val journal =
            securityDao.getJournalById(journalId)
              ?: throw IllegalStateException("Journal $journalId no longer exists.")
          val pages = journalDao.getPagesForJournalOnce(journalId)
          val existingAudio = audioAttachmentDao?.getForJournalOnce(journalId).orEmpty()

          val dek = CryptoEngine.generateDek()
          try {
            val encodedMeta = encodeJournalMetadata(journal.title, journal.coverImagePath)
            val metaAad = CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "journal_meta")
            val encMeta = CryptoEngine.encryptString(dek, encodedMeta, metaAad)
            val roundTripMeta = CryptoEngine.decryptString(dek, encMeta, metaAad)
            check(roundTripMeta == encodedMeta) { "Journal metadata verification failed." }

            val now = clockMs()
            val encryptedPages =
              pages.map { page ->
                val titleAad =
                  CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "page_title_${page.id}")
                val contentAad =
                  CryptoEngine.buildAad(
                    ProtectedScope.JOURNAL,
                    journalId,
                    "page_content_${page.id}",
                  )
                val encTitle = CryptoEngine.encryptString(dek, page.title, titleAad)
                val encContent = CryptoEngine.encryptString(dek, page.content, contentAad)

                check(
                  CryptoEngine.decryptString(dek, encTitle, titleAad) == page.title &&
                    CryptoEngine.decryptString(dek, encContent, contentAad) == page.content
                ) {
                  "Journal page ${page.id} decryption verification failed."
                }

                page.copy(
                  title = "",
                  content = "",
                  isProtected = true,
                  encryptedTitle = encTitle,
                  encryptedContent = encContent,
                  encryptionVersion = CryptoEngine.CURRENT_ENCRYPTION_VERSION,
                  updatedAt = now,
                )
              }

            val stagedAudioFiles = mutableListOf<Pair<File?, File>>()
            val encryptedAudio =
              try {
                existingAudio.map { att ->
                  encryptExistingAudioAttachment(
                    scope = ProtectedScope.JOURNAL,
                    targetId = journalId,
                    dek = dek,
                    attachment = att,
                    now = now,
                    stagedFilesOut = stagedAudioFiles,
                  )
                }
              } catch (e: Exception) {
                stagedAudioFiles.forEach { (_, newFile) ->
                  AudioStorageHelper.secureDeleteFile(newFile)
                }
                throw e
              }

            val record =
              createProtectedRecord(
                scope = ProtectedScope.JOURNAL,
                targetId = journalId,
                method = method,
                rawCredential = rawCredential,
                dek = dek,
                biometricEnrolledCipher = biometricEnrolledCipher,
                hardwareBackedBiometric = hardwareBackedBiometric,
                recoveryCode = recoveryCode,
                deviceCredentialEnrolledCipher = deviceCredentialEnrolledCipher,
              )
            verifyWrappedDek(record, method, rawCredential, dek)
            if (!recoveryCode.isNullOrBlank()) {
              verifyRecoveryWrappedDek(record, recoveryCode, dek)
            }

            val encryptedJournal =
              journal.copy(
                title = "",
                coverImagePath = journal.coverImagePath,
                isProtected = true,
                encryptedMetadata = encMeta,
                encryptionVersion = CryptoEngine.CURRENT_ENCRYPTION_VERSION,
                updatedAt = now,
              )
            try {
              securityDao.commitProtectedJournal(
                encryptedJournal,
                encryptedPages,
                record,
                encryptedAudio,
              )
            } catch (e: Exception) {
              stagedAudioFiles.forEach { (_, newFile) ->
                AudioStorageHelper.secureDeleteFile(newFile)
              }
              throw e
            }
            stagedAudioFiles.forEach { (oldFile, _) ->
              AudioStorageHelper.secureDeleteFile(oldFile)
            }
            storeActiveDek(ProtectedScope.JOURNAL, journalId, dek, markAuthenticated = true)
            if (biometricEnrolledCipher == null) {
              keystoreBackend.deleteKey(biometricAlias(ProtectedScope.JOURNAL, journalId))
            }
            if (deviceCredentialEnrolledCipher == null) {
              keystoreBackend.deleteKey(deviceCredentialAlias(ProtectedScope.JOURNAL, journalId))
            }
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun prepareBiometricEnrollmentCipher(
    scope: ProtectedScope,
    targetId: Long,
  ): BiometricCipherInitResult =
    withContext(ioDispatcher) {
      val alias = biometricAlias(scope, targetId)
      keystoreBackend.generateBiometricBoundKey(alias)
      keystoreBackend.createBiometricEncryptCipher(alias)
    }

  suspend fun prepareBiometricUnlockCipher(
    scope: ProtectedScope,
    targetId: Long,
  ): BiometricCipherInitResult =
    withContext(ioDispatcher) {
      val key = recordKey(scope, targetId)
      val record =
        securityDao.getRecord(key)
          ?: return@withContext BiometricCipherInitResult(
            cipher = null,
            hardwareBacked = false,
            errorMessage = "Protection metadata missing.",
          )
      val wrapped = record.biometricWrappedDekBase64
      val alias = record.biometricKeyAlias
      if (!record.biometricEnabled || wrapped.isNullOrBlank() || alias.isNullOrBlank()) {
        return@withContext BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "Fingerprint unlock is not enabled for this item.",
        )
      }
      val (iv, _) =
        runCatching { CryptoEngine.unpackIvAndCiphertext(wrapped) }
          .getOrElse {
            return@withContext BiometricCipherInitResult(
              cipher = null,
              hardwareBacked = false,
              errorMessage = "Biometric key wrapper is corrupted.",
            )
          }
      val initResult = keystoreBackend.createBiometricDecryptCipher(alias, iv)
      if (initResult.permanentlyInvalidated) {
        // Clear ONLY biometric wrapper so primary PIN/Pattern/Password recovery stays 100% intact.
        securityDao.upsertRecord(
          record.copy(
            biometricEnabled = false,
            biometricWrappedDekBase64 = null,
            biometricKeyAlias = null,
            updatedAt = clockMs(),
          )
        )
        keystoreBackend.deleteKey(alias)
      }
      initResult
    }

  suspend fun unlockWithCredential(
    scope: ProtectedScope,
    targetId: Long,
    rawCredential: String,
  ): UnlockOutcome =
    withContext(ioDispatcher) {
      mutex.withLock {
        val key = recordKey(scope, targetId)
        val record =
          securityDao.getRecord(key)
            ?: return@withLock UnlockOutcome.Error("Protection record not found.")

        val now = clockMs()
        val lockoutRemaining = record.lockoutUntilEpochMs - now
        if (lockoutRemaining > 0L) {
          return@withLock UnlockOutcome.LockedOut(lockoutRemaining)
        }

        val method = PrimaryAuthMethod.fromStoredName(record.authMethod)
        val normalized = CredentialValidator.normalizeCredential(method, rawCredential)
        val salt = Base64.decode(record.kdfSaltBase64, Base64.NO_WRAP)
        val kdfParams =
          KdfParams(
            algorithm = record.kdfAlgorithm,
            memoryKiB = record.kdfMemoryKiB,
            iterations = record.kdfIterations,
            parallelism = record.kdfParallelism,
          )
        val kek = withContext(kdfDispatcher) { CryptoEngine.deriveKekArgon2id(normalized, salt, kdfParams) }
        try {
          val wrapped = Base64.decode(record.credentialWrappedDekBase64, Base64.NO_WRAP)
          val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_cred")
          val dek = CryptoEngine.decryptBytes(kek, wrapped, aad)
          try {
            securityDao.updateFailureState(key, 0, 0L, now)
            storeActiveDek(scope, targetId, dek, markAuthenticated = true)
            UnlockOutcome.Success(unlockedViaBiometric = false)
          } finally {
            dek.fill(0)
          }
        } catch (_: Exception) {
          val nextFailures = record.failedAttempts + 1
          val backoffMs = computeBackoffMs(nextFailures)
          val nextLockoutUntil = if (backoffMs > 0L) now + backoffMs else 0L
          securityDao.updateFailureState(key, nextFailures, nextLockoutUntil, now)
          UnlockOutcome.InvalidCredential(
            failedAttempts = nextFailures,
            lockoutRemainingMs = backoffMs,
          )
        } finally {
          kek.fill(0)
        }
      }
    }

  suspend fun unlockWithBiometricCipher(
    scope: ProtectedScope,
    targetId: Long,
    authenticatedCipher: Cipher,
  ): UnlockOutcome =
    withContext(ioDispatcher) {
      mutex.withLock {
        val key = recordKey(scope, targetId)
        val record =
          securityDao.getRecord(key)
            ?: return@withLock UnlockOutcome.Error("Protection record not found.")
        val wrapped =
          record.biometricWrappedDekBase64
            ?: return@withLock UnlockOutcome.BiometricUnavailable(
              "Fingerprint unlock is disabled. Please use your primary credential."
            )
        return@withLock try {
          val (_, ciphertext) = CryptoEngine.unpackIvAndCiphertext(wrapped)
          val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_bio")
          authenticatedCipher.updateAAD(aad)
          val dek = authenticatedCipher.doFinal(ciphertext)
          try {
            securityDao.updateFailureState(key, 0, 0L, clockMs())
            storeActiveDek(scope, targetId, dek, markAuthenticated = true)
            UnlockOutcome.Success(unlockedViaBiometric = true)
          } finally {
            dek.fill(0)
          }
        } catch (_: Exception) {
          UnlockOutcome.Error("Biometric decryption failed. Use your primary PIN/Pattern/Password.")
        }
      }
    }

  suspend fun enableBiometricAfterUnlock(
    scope: ProtectedScope,
    targetId: Long,
    authenticatedCipher: Cipher,
    hardwareBacked: Boolean,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("Unlock item before enabling fingerprint.")
          val record =
            securityDao.getRecord(key)
              ?: throw IllegalStateException("Protection record missing.")
          try {
            val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_bio")
            authenticatedCipher.updateAAD(aad)
            val encryptedDek = authenticatedCipher.doFinal(dek)
            val packed = CryptoEngine.packIvAndCiphertext(authenticatedCipher.iv, encryptedDek)
            securityDao.upsertRecord(
              record.copy(
                biometricEnabled = true,
                biometricWrappedDekBase64 = packed,
                biometricKeyAlias = biometricAlias(scope, targetId),
                hardwareBackedReported = hardwareBacked,
                updatedAt = clockMs(),
              )
            )
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun disableBiometric(scope: ProtectedScope, targetId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          val record = securityDao.getRecord(key) ?: return@runCatching
          val alias = record.biometricKeyAlias ?: biometricAlias(scope, targetId)
          keystoreBackend.deleteKey(alias)
          securityDao.upsertRecord(
            record.copy(
              biometricEnabled = false,
              biometricWrappedDekBase64 = null,
              biometricKeyAlias = null,
              updatedAt = clockMs(),
            )
          )
        }
      }
    }

  suspend fun prepareDeviceCredentialEnrollmentKey(
    scope: ProtectedScope,
    targetId: Long,
  ): Boolean =
    withContext(ioDispatcher) {
      keystoreBackend.generateDeviceCredentialBoundKey(deviceCredentialAlias(scope, targetId))
    }

  suspend fun createDeviceCredentialEnrollCipher(
    scope: ProtectedScope,
    targetId: Long,
  ): BiometricCipherInitResult =
    withContext(ioDispatcher) {
      keystoreBackend.createDeviceCredentialEncryptCipher(deviceCredentialAlias(scope, targetId))
    }

  suspend fun enrollDeviceCredentialAfterUnlock(
    scope: ProtectedScope,
    targetId: Long,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      val alias = deviceCredentialAlias(scope, targetId)
      val cipherRes = keystoreBackend.createDeviceCredentialEncryptCipher(alias)
      val cipher =
        cipherRes.cipher
          ?: return@withContext Result.failure(
            IllegalStateException(
              cipherRes.errorMessage ?: "Device screen lock verification is required."
            )
          )
      enableDeviceCredentialWithCipher(scope, targetId, cipher)
    }

  suspend fun enableDeviceCredentialWithCipher(
    scope: ProtectedScope,
    targetId: Long,
    authenticatedCipher: Cipher,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("Unlock item before enabling device credential recovery.")
          val record =
            securityDao.getRecord(key) ?: throw IllegalStateException("Protection record missing.")
          try {
            val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_devcred")
            authenticatedCipher.updateAAD(aad)
            val encryptedDek = authenticatedCipher.doFinal(dek)
            val packed = CryptoEngine.packIvAndCiphertext(authenticatedCipher.iv, encryptedDek)
            securityDao.upsertRecord(
              record.copy(
                deviceCredentialEnabled = true,
                deviceCredentialWrappedDekBase64 = packed,
                deviceCredentialKeyAlias = deviceCredentialAlias(scope, targetId),
                updatedAt = clockMs(),
              )
            )
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun disableDeviceCredential(scope: ProtectedScope, targetId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          val record = securityDao.getRecord(key) ?: return@runCatching
          val alias = record.deviceCredentialKeyAlias ?: deviceCredentialAlias(scope, targetId)
          keystoreBackend.deleteKey(alias)
          securityDao.upsertRecord(
            record.copy(
              deviceCredentialEnabled = false,
              deviceCredentialWrappedDekBase64 = null,
              deviceCredentialKeyAlias = null,
              updatedAt = clockMs(),
            )
          )
        }
      }
    }

  suspend fun enableOrRegenerateRecoveryCodeAfterUnlock(
    scope: ProtectedScope,
    targetId: Long,
    rawRecoveryCode: String,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      if (!OfflineRecoveryCode.isValidFormat(rawRecoveryCode)) {
        return@withContext Result.failure(
          IllegalArgumentException("Recovery code must be at least 16 characters.")
        )
      }
      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("Unlock item before updating its recovery code.")
          val record =
            securityDao.getRecord(key) ?: throw IllegalStateException("Protection record missing.")
          try {
            val salt = CryptoEngine.generateSalt()
            val params = KdfParams()
            val normalized = OfflineRecoveryCode.normalizeRaw(rawRecoveryCode)
            val recoveryKek =
              withContext(kdfDispatcher) {
                CryptoEngine.deriveKekArgon2id(normalized, salt, params)
              }
            try {
              val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_recovery")
              val wrappedDek = CryptoEngine.encryptBytes(recoveryKek, dek, aad)
              val updated =
                record.copy(
                  recoveryEnabled = true,
                  recoverySaltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                  recoveryKdfAlgorithm = params.algorithm,
                  recoveryKdfIterations = params.iterations,
                  recoveryKdfMemoryKiB = params.memoryKiB,
                  recoveryKdfParallelism = params.parallelism,
                  recoveryWrappedDekBase64 = Base64.encodeToString(wrappedDek, Base64.NO_WRAP),
                  recoveryFailedAttempts = 0,
                  recoveryLockoutUntilEpochMs = 0L,
                  updatedAt = clockMs(),
                )
              verifyRecoveryWrappedDek(updated, rawRecoveryCode, dek)
              securityDao.upsertRecord(updated)
            } finally {
              recoveryKek.fill(0)
            }
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun unlockWithRecoveryCode(
    scope: ProtectedScope,
    targetId: Long,
    rawRecoveryCode: String,
  ): UnlockOutcome =
    withContext(ioDispatcher) {
      mutex.withLock {
        val key = recordKey(scope, targetId)
        val record =
          securityDao.getRecord(key)
            ?: return@withLock UnlockOutcome.Error("Protection record not found.")

        val wrappedB64 = record.recoveryWrappedDekBase64
        val saltB64 = record.recoverySaltBase64
        if (!record.recoveryEnabled || wrappedB64.isNullOrBlank() || saltB64.isNullOrBlank()) {
          return@withLock UnlockOutcome.Error("Offline recovery code is not configured for this item.")
        }

        val now = clockMs()
        val lockoutRemaining = record.recoveryLockoutUntilEpochMs - now
        if (lockoutRemaining > 0L) {
          return@withLock UnlockOutcome.LockedOut(lockoutRemaining)
        }

        if (!OfflineRecoveryCode.isValidFormat(rawRecoveryCode)) {
          val nextFailures = record.recoveryFailedAttempts + 1
          val backoffMs = computeBackoffMs(nextFailures)
          val nextLockoutUntil = if (backoffMs > 0L) now + backoffMs else 0L
          securityDao.updateRecoveryFailureState(key, nextFailures, nextLockoutUntil, now)
          return@withLock UnlockOutcome.InvalidCredential(nextFailures, backoffMs)
        }

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val kdfParams =
          KdfParams(
            algorithm = record.recoveryKdfAlgorithm ?: "ARGON2ID_V1",
            memoryKiB = record.recoveryKdfMemoryKiB.takeIf { it > 0 } ?: 16_384,
            iterations = record.recoveryKdfIterations.takeIf { it > 0 } ?: 3,
            parallelism = record.recoveryKdfParallelism.takeIf { it > 0 } ?: 1,
          )
        val normalized = OfflineRecoveryCode.normalizeRaw(rawRecoveryCode)
        val kek =
          withContext(kdfDispatcher) { CryptoEngine.deriveKekArgon2id(normalized, salt, kdfParams) }
        try {
          val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
          val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_recovery")
          val dek = CryptoEngine.decryptBytes(kek, wrapped, aad)
          try {
            securityDao.updateFailureState(key, 0, 0L, now)
            securityDao.updateRecoveryFailureState(key, 0, 0L, now)
            storeActiveDek(scope, targetId, dek, markAuthenticated = true)
            UnlockOutcome.Success(unlockedViaBiometric = false)
          } finally {
            dek.fill(0)
          }
        } catch (_: Exception) {
          val nextFailures = record.recoveryFailedAttempts + 1
          val backoffMs = computeBackoffMs(nextFailures)
          val nextLockoutUntil = if (backoffMs > 0L) now + backoffMs else 0L
          securityDao.updateRecoveryFailureState(key, nextFailures, nextLockoutUntil, now)
          UnlockOutcome.InvalidCredential(
            failedAttempts = nextFailures,
            lockoutRemainingMs = backoffMs,
          )
        } finally {
          kek.fill(0)
        }
      }
    }

  suspend fun unlockWithDeviceCredential(
    scope: ProtectedScope,
    targetId: Long,
  ): UnlockOutcome =
    withContext(ioDispatcher) {
      mutex.withLock {
        val key = recordKey(scope, targetId)
        val record =
          securityDao.getRecord(key)
            ?: return@withLock UnlockOutcome.Error("Protection record not found.")
        val wrapped = record.deviceCredentialWrappedDekBase64
        val alias = record.deviceCredentialKeyAlias
        if (!record.deviceCredentialEnabled || wrapped.isNullOrBlank() || alias.isNullOrBlank()) {
          return@withLock UnlockOutcome.Error(
            "Android device lock recovery is not configured for this item."
          )
        }
        val (iv, ciphertext) =
          runCatching { CryptoEngine.unpackIvAndCiphertext(wrapped) }
            .getOrElse {
              return@withLock UnlockOutcome.Error("Device credential key wrapper is corrupted.")
            }
        val initRes = keystoreBackend.createDeviceCredentialDecryptCipher(alias, iv)
        if (initRes.permanentlyInvalidated) {
          securityDao.upsertRecord(
            record.copy(
              deviceCredentialEnabled = false,
              deviceCredentialWrappedDekBase64 = null,
              deviceCredentialKeyAlias = null,
              updatedAt = clockMs(),
            )
          )
          keystoreBackend.deleteKey(alias)
          return@withLock UnlockOutcome.Error(
            initRes.errorMessage
              ?: "Device lock changed; please recover using your offline recovery code or fingerprint."
          )
        }
        val cipher =
          initRes.cipher
            ?: return@withLock UnlockOutcome.Error(
              initRes.errorMessage ?: "Device lock authentication did not unlock the key."
            )
        return@withLock try {
          val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_devcred")
          cipher.updateAAD(aad)
          val dek = cipher.doFinal(ciphertext)
          try {
            val now = clockMs()
            securityDao.updateFailureState(key, 0, 0L, now)
            securityDao.updateRecoveryFailureState(key, 0, 0L, now)
            storeActiveDek(scope, targetId, dek, markAuthenticated = true)
            UnlockOutcome.Success(unlockedViaBiometric = false)
          } finally {
            dek.fill(0)
          }
        } catch (_: Exception) {
          UnlockOutcome.Error(
            "Device credential decryption failed. Use your offline recovery code or fingerprint."
          )
        }
      }
    }

  suspend fun resetPrimaryCredentialAfterRecovery(
    scope: ProtectedScope,
    targetId: Long,
    newMethod: PrimaryAuthMethod,
    newRawCredential: String,
  ): Result<Unit> =
    resetPrimaryCredentialWithRotation(scope, targetId, newMethod, newRawCredential).map { Unit }

  /**
   * Resets the primary credential after recovery verification and, when an offline recovery code is
   * enabled for this item, atomically rotates the recovery code (invalidating the previous code so
   * it can never be reused). Returns the freshly generated recovery code for one-time display, or
   * null if recovery codes were not enabled on this item.
   */
  suspend fun resetPrimaryCredentialWithRotation(
    scope: ProtectedScope,
    targetId: Long,
    newMethod: PrimaryAuthMethod,
    newRawCredential: String,
  ): Result<String?> =
    withContext(ioDispatcher) {
      val validationError = CredentialValidator.validate(newMethod, newRawCredential)
      if (validationError != null) {
        return@withContext Result.failure(IllegalArgumentException(validationError))
      }
      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          check(authenticatedSessionKeys.contains(key)) {
            "Recovery verification is required before resetting the lock credential."
          }
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("Recovered encryption key is not active.")
          val record =
            securityDao.getRecord(key)
              ?: throw IllegalStateException("Protection record missing.")
          try {
            val newSalt = CryptoEngine.generateSalt()
            val kdfParams = KdfParams()
            val normalizedNew = CredentialValidator.normalizeCredential(newMethod, newRawCredential)
            val newKek =
              withContext(kdfDispatcher) {
                CryptoEngine.deriveKekArgon2id(normalizedNew, newSalt, kdfParams)
              }
            val rotatedCode: String? =
              if (record.recoveryEnabled) OfflineRecoveryCode.generate() else null
            try {
              val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_cred")
              val newWrappedDek = CryptoEngine.encryptBytes(newKek, dek, aad)
              val now = clockMs()
              var updatedRecord =
                record.copy(
                  authMethod = newMethod.name,
                  kdfAlgorithm = kdfParams.algorithm,
                  kdfSaltBase64 = Base64.encodeToString(newSalt, Base64.NO_WRAP),
                  kdfIterations = kdfParams.iterations,
                  kdfMemoryKiB = kdfParams.memoryKiB,
                  kdfParallelism = kdfParams.parallelism,
                  credentialWrappedDekBase64 = Base64.encodeToString(newWrappedDek, Base64.NO_WRAP),
                  failedAttempts = 0,
                  lockoutUntilEpochMs = 0L,
                  recoveryFailedAttempts = 0,
                  recoveryLockoutUntilEpochMs = 0L,
                  updatedAt = now,
                )
              if (rotatedCode != null) {
                val recSalt = CryptoEngine.generateSalt()
                val recParams = KdfParams()
                val recNormalized = OfflineRecoveryCode.normalizeRaw(rotatedCode)
                val recKek =
                  withContext(kdfDispatcher) {
                    CryptoEngine.deriveKekArgon2id(recNormalized, recSalt, recParams)
                  }
                try {
                  val recAad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_recovery")
                  val recWrapped = CryptoEngine.encryptBytes(recKek, dek, recAad)
                  updatedRecord =
                    updatedRecord.copy(
                      recoveryEnabled = true,
                      recoverySaltBase64 = Base64.encodeToString(recSalt, Base64.NO_WRAP),
                      recoveryKdfAlgorithm = recParams.algorithm,
                      recoveryKdfIterations = recParams.iterations,
                      recoveryKdfMemoryKiB = recParams.memoryKiB,
                      recoveryKdfParallelism = recParams.parallelism,
                      recoveryWrappedDekBase64 = Base64.encodeToString(recWrapped, Base64.NO_WRAP),
                    )
                } finally {
                  recKek.fill(0)
                }
              }
              verifyWrappedDek(updatedRecord, newMethod, newRawCredential, dek)
              if (rotatedCode != null) {
                verifyRecoveryWrappedDek(updatedRecord, rotatedCode, dek)
              }
              securityDao.upsertRecord(updatedRecord)
              rotatedCode
            } finally {
              newKek.fill(0)
            }
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun changeAuthMethod(
    scope: ProtectedScope,
    targetId: Long,
    currentRawCredential: String,
    newMethod: PrimaryAuthMethod,
    newRawCredential: String,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      val validationError = CredentialValidator.validate(newMethod, newRawCredential)
      if (validationError != null) {
        return@withContext Result.failure(IllegalArgumentException(validationError))
      }

      val verifyResult = unlockWithCredential(scope, targetId, currentRawCredential)
      if (verifyResult !is UnlockOutcome.Success) {
        val message =
          when (verifyResult) {
            is UnlockOutcome.LockedOut ->
              "Locked out for ${(verifyResult.remainingMs / 1000L).coerceAtLeast(1)}s."
            is UnlockOutcome.InvalidCredential -> "Current credential is incorrect."
            is UnlockOutcome.Error -> verifyResult.message
            else -> "Current credential could not be verified."
          }
        return@withContext Result.failure(SecurityException(message))
      }

      mutex.withLock {
        runCatching {
          val key = recordKey(scope, targetId)
          val record =
            securityDao.getRecord(key)
              ?: throw IllegalStateException("Protection record missing.")
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("DEK missing after verification.")
          try {
            val newSalt = CryptoEngine.generateSalt()
            val kdfParams = KdfParams()
            val normalizedNew = CredentialValidator.normalizeCredential(newMethod, newRawCredential)
            val newKek =
              withContext(kdfDispatcher) {
                CryptoEngine.deriveKekArgon2id(normalizedNew, newSalt, kdfParams)
              }
            try {
              val aad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_cred")
              val newWrappedDek = CryptoEngine.encryptBytes(newKek, dek, aad)
              val updatedRecord =
                record.copy(
                  authMethod = newMethod.name,
                  kdfAlgorithm = kdfParams.algorithm,
                  kdfSaltBase64 = Base64.encodeToString(newSalt, Base64.NO_WRAP),
                  kdfIterations = kdfParams.iterations,
                  kdfMemoryKiB = kdfParams.memoryKiB,
                  kdfParallelism = kdfParams.parallelism,
                  credentialWrappedDekBase64 = Base64.encodeToString(newWrappedDek, Base64.NO_WRAP),
                  failedAttempts = 0,
                  lockoutUntilEpochMs = 0L,
                  updatedAt = clockMs(),
                )
              verifyWrappedDek(updatedRecord, newMethod, newRawCredential, dek)
              securityDao.upsertRecord(updatedRecord)
            } finally {
              newKek.fill(0)
            }
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun removeNoteProtection(noteId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val key = recordKey(ProtectedScope.NOTE, noteId)
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("Unlock note before removing protection.")
          val note =
            securityDao.getNoteById(noteId)
              ?: throw IllegalStateException("Note $noteId no longer exists.")
          try {
            val plainTitle =
              note.encryptedTitle?.let {
                CryptoEngine.decryptString(
                  dek,
                  it,
                  CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "title"),
                )
              } ?: note.title
            val plainContent =
              note.encryptedContent?.let {
                CryptoEngine.decryptString(
                  dek,
                  it,
                  CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "content"),
                )
              } ?: note.content

            val existingAudio =
              audioAttachmentDao
                ?.getForParentOnce(AudioAttachmentEntity.SCOPE_NOTE, noteId)
                .orEmpty()
            val stagedPlainFiles = mutableListOf<Pair<File?, File>>()
            val now = clockMs()
            val restoredAudio =
              try {
                existingAudio.map { att ->
                  decryptExistingAudioAttachment(
                    scope = ProtectedScope.NOTE,
                    targetId = noteId,
                    dek = dek,
                    attachment = att,
                    now = now,
                    stagedFilesOut = stagedPlainFiles,
                  )
                }
              } catch (e: Exception) {
                stagedPlainFiles.forEach { (_, newFile) -> AudioStorageHelper.secureDeleteFile(newFile) }
                throw e
              }

            val restoredNote =
              note.copy(
                title = plainTitle,
                content = plainContent,
                isProtected = false,
                encryptedTitle = null,
                encryptedContent = null,
                encryptionVersion = 0,
                updatedAt = now,
              )
            try {
              securityDao.commitUnprotectedNote(restoredNote, key, restoredAudio)
            } catch (e: Exception) {
              stagedPlainFiles.forEach { (_, newFile) -> AudioStorageHelper.secureDeleteFile(newFile) }
              throw e
            }
            stagedPlainFiles.forEach { (oldEnc, _) -> AudioStorageHelper.secureDeleteFile(oldEnc) }
            keystoreBackend.deleteKey(biometricAlias(ProtectedScope.NOTE, noteId))
            keystoreBackend.deleteKey(deviceCredentialAlias(ProtectedScope.NOTE, noteId))
            activeDeks.remove(key)?.fill(0)
            authenticatedSessionKeys.remove(key)
            _unlockedKeys.value = activeDeks.keys.toSet()
            _authenticatedKeys.value = authenticatedSessionKeys.toSet()
            refreshWindowSecureFlag()
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  suspend fun removeJournalProtection(journalId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      mutex.withLock {
        runCatching {
          val key = recordKey(ProtectedScope.JOURNAL, journalId)
          val dek =
            activeDeks[key]?.copyOf()
              ?: throw IllegalStateException("Unlock journal before removing protection.")
          val journal =
            securityDao.getJournalById(journalId)
              ?: throw IllegalStateException("Journal $journalId no longer exists.")
          val pages = journalDao.getPagesForJournalOnce(journalId)
          val existingAudio = audioAttachmentDao?.getForJournalOnce(journalId).orEmpty()
          try {
            val meta =
              journal.encryptedMetadata?.let {
                decodeJournalMetadata(
                  CryptoEngine.decryptString(
                    dek,
                    it,
                    CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "journal_meta"),
                  )
                )
              } ?: DecryptedJournalMetadata(journal.title, journal.coverImagePath)

            val now = clockMs()
            val plainPages =
              pages.map { page ->
                val plainTitle =
                  page.encryptedTitle?.let {
                    CryptoEngine.decryptString(
                      dek,
                      it,
                      CryptoEngine.buildAad(
                        ProtectedScope.JOURNAL,
                        journalId,
                        "page_title_${page.id}",
                      ),
                    )
                  } ?: page.title
                val plainContent =
                  page.encryptedContent?.let {
                    CryptoEngine.decryptString(
                      dek,
                      it,
                      CryptoEngine.buildAad(
                        ProtectedScope.JOURNAL,
                        journalId,
                        "page_content_${page.id}",
                      ),
                    )
                  } ?: page.content
                page.copy(
                  title = plainTitle,
                  content = plainContent,
                  isProtected = false,
                  encryptedTitle = null,
                  encryptedContent = null,
                  encryptionVersion = 0,
                  updatedAt = now,
                )
              }

            val stagedPlainAudio = mutableListOf<Pair<File?, File>>()
            val plainAudio =
              try {
                existingAudio.map { att ->
                  decryptExistingAudioAttachment(
                    scope = ProtectedScope.JOURNAL,
                    targetId = journalId,
                    dek = dek,
                    attachment = att,
                    now = now,
                    stagedFilesOut = stagedPlainAudio,
                  )
                }
              } catch (e: Exception) {
                stagedPlainAudio.forEach { (_, newFile) ->
                  AudioStorageHelper.secureDeleteFile(newFile)
                }
                throw e
              }

            val restoredJournal =
              journal.copy(
                title = meta.title.ifBlank { "My Journal" },
                coverImagePath = journal.coverImagePath ?: meta.coverImagePath,
                isProtected = false,
                encryptedMetadata = null,
                encryptionVersion = 0,
                updatedAt = now,
              )
            try {
              securityDao.commitUnprotectedJournal(restoredJournal, plainPages, key, plainAudio)
            } catch (e: Exception) {
              stagedPlainAudio.forEach { (_, newFile) ->
                AudioStorageHelper.secureDeleteFile(newFile)
              }
              throw e
            }
            stagedPlainAudio.forEach { (oldEnc, _) -> AudioStorageHelper.secureDeleteFile(oldEnc) }
            keystoreBackend.deleteKey(biometricAlias(ProtectedScope.JOURNAL, journalId))
            keystoreBackend.deleteKey(deviceCredentialAlias(ProtectedScope.JOURNAL, journalId))
            activeDeks.remove(key)?.fill(0)
            authenticatedSessionKeys.remove(key)
            _unlockedKeys.value = activeDeks.keys.toSet()
            _authenticatedKeys.value = authenticatedSessionKeys.toSet()
            refreshWindowSecureFlag()
          } finally {
            dek.fill(0)
          }
        }
      }
    }

  fun decryptNote(noteId: Long, encryptedTitle: String?, encryptedContent: String?): Result<DecryptedNoteContent> =
    runCatching {
      val dek =
        activeDeks[recordKey(ProtectedScope.NOTE, noteId)]
          ?: throw IllegalStateException("Protected note is locked.")
      val title =
        encryptedTitle?.let {
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "title"),
          )
        } ?: ""
      val content =
        encryptedContent?.let {
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "content"),
          )
        } ?: ""
      DecryptedNoteContent(title = title, content = content)
    }

  fun encryptNoteFields(noteId: Long, title: String, content: String): Result<Pair<String, String>> =
    runCatching {
      val dek =
        activeDeks[recordKey(ProtectedScope.NOTE, noteId)]
          ?: throw IllegalStateException("Protected note is locked.")
      val encTitle =
        CryptoEngine.encryptString(
          dek,
          title,
          CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "title"),
        )
      val encContent =
        CryptoEngine.encryptString(
          dek,
          content,
          CryptoEngine.buildAad(ProtectedScope.NOTE, noteId, "content"),
        )
      encTitle to encContent
    }

  fun decryptJournalMetadata(journal: JournalEntity): Result<DecryptedJournalMetadata> =
    runCatching {
      if (!journal.isProtected) {
        return@runCatching DecryptedJournalMetadata(journal.title, journal.coverImagePath)
      }
      val dek =
        activeDeks[recordKey(ProtectedScope.JOURNAL, journal.id)]
          ?: throw IllegalStateException("Protected journal is locked.")
      val raw =
        journal.encryptedMetadata?.let {
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(ProtectedScope.JOURNAL, journal.id, "journal_meta"),
          )
        } ?: return@runCatching DecryptedJournalMetadata("My Journal", null)
      decodeJournalMetadata(raw)
    }

  fun encryptJournalMetadata(journalId: Long, title: String, coverImagePath: String?): Result<String> =
    runCatching {
      val dek =
        activeDeks[recordKey(ProtectedScope.JOURNAL, journalId)]
          ?: throw IllegalStateException("Protected journal is locked.")
      val json = encodeJournalMetadata(title, coverImagePath)
      CryptoEngine.encryptString(
        dek,
        json,
        CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "journal_meta"),
      )
    }

  fun decryptJournalPage(journalId: Long, page: JournalPageEntity): Result<DecryptedJournalPageContent> =
    runCatching {
      if (!page.isProtected) {
        return@runCatching DecryptedJournalPageContent(page.title, page.content)
      }
      val dek =
        activeDeks[recordKey(ProtectedScope.JOURNAL, journalId)]
          ?: throw IllegalStateException("Protected journal is locked.")
      val title =
        page.encryptedTitle?.let {
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "page_title_${page.id}"),
          )
        } ?: ""
      val content =
        page.encryptedContent?.let {
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "page_content_${page.id}"),
          )
        } ?: ""
      DecryptedJournalPageContent(title = title, content = content)
    }

  fun encryptJournalPageFields(
    journalId: Long,
    pageId: Long,
    title: String,
    content: String,
  ): Result<Pair<String, String>> =
    runCatching {
      val dek =
        activeDeks[recordKey(ProtectedScope.JOURNAL, journalId)]
          ?: throw IllegalStateException("Protected journal is locked.")
      val encTitle =
        CryptoEngine.encryptString(
          dek,
          title,
          CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "page_title_$pageId"),
        )
      val encContent =
        CryptoEngine.encryptString(
          dek,
          content,
          CryptoEngine.buildAad(ProtectedScope.JOURNAL, journalId, "page_content_$pageId"),
        )
      encTitle to encContent
    }

  private suspend fun createProtectedRecord(
    scope: ProtectedScope,
    targetId: Long,
    method: PrimaryAuthMethod,
    rawCredential: String,
    dek: ByteArray,
    biometricEnrolledCipher: Cipher?,
    hardwareBackedBiometric: Boolean,
    recoveryCode: String? = null,
    deviceCredentialEnrolledCipher: Cipher? = null,
  ): ProtectedRecordEntity {
    val salt = CryptoEngine.generateSalt()
    val kdfParams = KdfParams()
    val normalized = CredentialValidator.normalizeCredential(method, rawCredential)
    val kek = withContext(kdfDispatcher) { CryptoEngine.deriveKekArgon2id(normalized, salt, kdfParams) }
    try {
      val credAad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_cred")
      val wrappedDek = CryptoEngine.encryptBytes(kek, dek, credAad)

      var biometricPacked: String? = null
      var alias: String? = null
      if (biometricEnrolledCipher != null) {
        val bioAad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_bio")
        biometricEnrolledCipher.updateAAD(bioAad)
        val encryptedDek = biometricEnrolledCipher.doFinal(dek)
        biometricPacked = CryptoEngine.packIvAndCiphertext(biometricEnrolledCipher.iv, encryptedDek)
        alias = biometricAlias(scope, targetId)
      }

      var recoverySaltB64: String? = null
      var recoveryAlgo: String? = null
      var recoveryIter = 0
      var recoveryMem = 0
      var recoveryPar = 0
      var recoveryWrappedB64: String? = null
      val hasRecoveryCode = !recoveryCode.isNullOrBlank()
      if (hasRecoveryCode) {
        require(OfflineRecoveryCode.isValidFormat(recoveryCode!!)) {
          "Recovery code format is invalid."
        }
        val recSalt = CryptoEngine.generateSalt()
        val recParams = KdfParams()
        val recNormalized = OfflineRecoveryCode.normalizeRaw(recoveryCode)
        val recKek =
          withContext(kdfDispatcher) {
            CryptoEngine.deriveKekArgon2id(recNormalized, recSalt, recParams)
          }
        try {
          val recAad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_recovery")
          val recWrapped = CryptoEngine.encryptBytes(recKek, dek, recAad)
          recoverySaltB64 = Base64.encodeToString(recSalt, Base64.NO_WRAP)
          recoveryAlgo = recParams.algorithm
          recoveryIter = recParams.iterations
          recoveryMem = recParams.memoryKiB
          recoveryPar = recParams.parallelism
          recoveryWrappedB64 = Base64.encodeToString(recWrapped, Base64.NO_WRAP)
        } finally {
          recKek.fill(0)
        }
      }

      var devCredPacked: String? = null
      var devCredAlias: String? = null
      if (deviceCredentialEnrolledCipher != null) {
        val dcAad = CryptoEngine.buildAad(scope, targetId, "dek_wrap_devcred")
        deviceCredentialEnrolledCipher.updateAAD(dcAad)
        val encryptedDek = deviceCredentialEnrolledCipher.doFinal(dek)
        devCredPacked =
          CryptoEngine.packIvAndCiphertext(deviceCredentialEnrolledCipher.iv, encryptedDek)
        devCredAlias = deviceCredentialAlias(scope, targetId)
      }

      return ProtectedRecordEntity(
        recordKey = recordKey(scope, targetId),
        scope = scope.name,
        targetId = targetId,
        authMethod = method.name,
        kdfAlgorithm = kdfParams.algorithm,
        kdfSaltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
        kdfIterations = kdfParams.iterations,
        kdfMemoryKiB = kdfParams.memoryKiB,
        kdfParallelism = kdfParams.parallelism,
        credentialWrappedDekBase64 = Base64.encodeToString(wrappedDek, Base64.NO_WRAP),
        biometricEnabled = biometricEnrolledCipher != null,
        biometricWrappedDekBase64 = biometricPacked,
        biometricKeyAlias = alias,
        hardwareBackedReported = hardwareBackedBiometric,
        failedAttempts = 0,
        lockoutUntilEpochMs = 0L,
        recoveryEnabled = hasRecoveryCode,
        recoverySaltBase64 = recoverySaltB64,
        recoveryKdfAlgorithm = recoveryAlgo,
        recoveryKdfIterations = recoveryIter,
        recoveryKdfMemoryKiB = recoveryMem,
        recoveryKdfParallelism = recoveryPar,
        recoveryWrappedDekBase64 = recoveryWrappedB64,
        recoveryFailedAttempts = 0,
        recoveryLockoutUntilEpochMs = 0L,
        deviceCredentialEnabled = deviceCredentialEnrolledCipher != null,
        deviceCredentialWrappedDekBase64 = devCredPacked,
        deviceCredentialKeyAlias = devCredAlias,
        updatedAt = clockMs(),
      )
    } finally {
      kek.fill(0)
    }
  }

  private suspend fun verifyRecoveryWrappedDek(
    record: ProtectedRecordEntity,
    rawRecoveryCode: String,
    expectedDek: ByteArray,
  ) {
    val scope = ProtectedScope.valueOf(record.scope)
    val saltB64 = requireNotNull(record.recoverySaltBase64)
    val wrappedB64 = requireNotNull(record.recoveryWrappedDekBase64)
    val salt = Base64.decode(saltB64, Base64.NO_WRAP)
    val params =
      KdfParams(
        algorithm = record.recoveryKdfAlgorithm ?: "ARGON2ID_V1",
        memoryKiB = record.recoveryKdfMemoryKiB,
        iterations = record.recoveryKdfIterations,
        parallelism = record.recoveryKdfParallelism,
      )
    val normalized = OfflineRecoveryCode.normalizeRaw(rawRecoveryCode)
    val kek = withContext(kdfDispatcher) { CryptoEngine.deriveKekArgon2id(normalized, salt, params) }
    try {
      val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
      val aad = CryptoEngine.buildAad(scope, record.targetId, "dek_wrap_recovery")
      val unwrapped = CryptoEngine.decryptBytes(kek, wrapped, aad)
      try {
        check(unwrapped.contentEquals(expectedDek)) {
          "Wrapped recovery DEK verification mismatch."
        }
      } finally {
        unwrapped.fill(0)
      }
    } finally {
      kek.fill(0)
    }
  }

  private suspend fun verifyWrappedDek(
    record: ProtectedRecordEntity,
    method: PrimaryAuthMethod,
    rawCredential: String,
    expectedDek: ByteArray,
  ) {
    val scope = ProtectedScope.valueOf(record.scope)
    val salt = Base64.decode(record.kdfSaltBase64, Base64.NO_WRAP)
    val params =
      KdfParams(
        algorithm = record.kdfAlgorithm,
        memoryKiB = record.kdfMemoryKiB,
        iterations = record.kdfIterations,
        parallelism = record.kdfParallelism,
      )
    val normalized = CredentialValidator.normalizeCredential(method, rawCredential)
    val kek = withContext(kdfDispatcher) { CryptoEngine.deriveKekArgon2id(normalized, salt, params) }
    try {
      val wrapped = Base64.decode(record.credentialWrappedDekBase64, Base64.NO_WRAP)
      val aad = CryptoEngine.buildAad(scope, record.targetId, "dek_wrap_cred")
      val unwrapped = CryptoEngine.decryptBytes(kek, wrapped, aad)
      try {
        check(unwrapped.contentEquals(expectedDek)) {
          "Wrapped DEK verification mismatch."
        }
      } finally {
        unwrapped.fill(0)
      }
    } finally {
      kek.fill(0)
    }
  }

  private fun computeBackoffMs(failedAttempts: Int): Long {
    return when {
      failedAttempts < 5 -> 0L
      failedAttempts == 5 -> 30_000L
      failedAttempts == 6 -> 60_000L
      failedAttempts == 7 -> 120_000L
      else -> 300_000L
    }
  }

  fun encryptAndStoreAudioAttachment(
    scope: ProtectedScope,
    targetId: Long,
    attachmentId: Long,
    plainAudioBytes: ByteArray,
    displayName: String,
    durationMs: Long,
    destEncryptedFile: File,
  ): Result<String> =
    runCatching {
      val dek =
        activeDeks[recordKey(scope, targetId)]
          ?: throw IllegalStateException("Protected item is locked.")
      val bytesAad = CryptoEngine.buildAad(scope, targetId, "audio_bytes_$attachmentId")
      val encryptedBytes = CryptoEngine.encryptBytes(dek, plainAudioBytes, bytesAad)
      destEncryptedFile.parentFile?.mkdirs()
      destEncryptedFile.writeBytes(encryptedBytes)
      val metaJson = encodeAudioMetadata(displayName, durationMs)
      val metaAad = CryptoEngine.buildAad(scope, targetId, "audio_meta_$attachmentId")
      val encMeta = CryptoEngine.encryptString(dek, metaJson, metaAad)
      check(CryptoEngine.decryptString(dek, encMeta, metaAad) == metaJson) {
        "Audio metadata verification failed."
      }
      encMeta
    }

  fun decryptAudioMetadata(
    scope: ProtectedScope,
    targetId: Long,
    attachment: AudioAttachmentEntity,
  ): Result<DecryptedAudioMetadata> =
    runCatching {
      if (!attachment.isProtected) {
        return@runCatching DecryptedAudioMetadata(
          displayName = attachment.displayName,
          durationMs = attachment.durationMs,
        )
      }
      val dek =
        activeDeks[recordKey(scope, targetId)]
          ?: throw IllegalStateException("Protected item is locked.")
      val raw =
        attachment.encryptedMetadata?.let {
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(scope, targetId, "audio_meta_${attachment.id}"),
          )
        } ?: return@runCatching DecryptedAudioMetadata("Recording", 0L)
      decodeAudioMetadata(raw)
    }

  fun decryptAudioBytes(
    scope: ProtectedScope,
    targetId: Long,
    attachment: AudioAttachmentEntity,
  ): Result<ByteArray> =
    runCatching {
      val dek =
        activeDeks[recordKey(scope, targetId)]
          ?: throw IllegalStateException("Protected item is locked.")
      val file = File(attachment.filePath)
      require(file.exists() && file.isFile) { "Protected audio file is missing." }
      val packed = file.readBytes()
      CryptoEngine.decryptBytes(
        dek,
        packed,
        CryptoEngine.buildAad(scope, targetId, "audio_bytes_${attachment.id}"),
      )
    }

  private fun encryptExistingAudioAttachment(
    scope: ProtectedScope,
    targetId: Long,
    dek: ByteArray,
    attachment: AudioAttachmentEntity,
    now: Long,
    stagedFilesOut: MutableList<Pair<File?, File>>,
  ): AudioAttachmentEntity {
    val oldFile = File(attachment.filePath)
    require(oldFile.exists() && oldFile.isFile) {
      "Audio file missing for attachment ${attachment.id}."
    }
    val plainBytes = oldFile.readBytes()
    val bytesAad = CryptoEngine.buildAad(scope, targetId, "audio_bytes_${attachment.id}")
    val encryptedBytes =
      try {
        CryptoEngine.encryptBytes(dek, plainBytes, bytesAad)
      } finally {
        plainBytes.fill(0)
      }
    val destFile =
      File(oldFile.parentFile, "enc_${attachment.id}_${System.nanoTime()}.enc").apply {
        parentFile?.mkdirs()
        writeBytes(encryptedBytes)
      }
    stagedFilesOut.add(oldFile to destFile)

    // Round-trip verify encrypted audio bytes before DB commit
    val verifyPlain = CryptoEngine.decryptBytes(dek, destFile.readBytes(), bytesAad)
    verifyPlain.fill(0)

    val metaJson = encodeAudioMetadata(attachment.displayName, attachment.durationMs)
    val metaAad = CryptoEngine.buildAad(scope, targetId, "audio_meta_${attachment.id}")
    val encMeta = CryptoEngine.encryptString(dek, metaJson, metaAad)
    check(CryptoEngine.decryptString(dek, encMeta, metaAad) == metaJson) {
      "Audio metadata verification failed for ${attachment.id}."
    }

    return attachment.copy(
      displayName = "",
      filePath = destFile.absolutePath,
      durationMs = 0L,
      isProtected = true,
      encryptedMetadata = encMeta,
      encryptionVersion = CryptoEngine.CURRENT_ENCRYPTION_VERSION,
      updatedAt = now,
    )
  }

  private fun decryptExistingAudioAttachment(
    scope: ProtectedScope,
    targetId: Long,
    dek: ByteArray,
    attachment: AudioAttachmentEntity,
    now: Long,
    stagedFilesOut: MutableList<Pair<File?, File>>,
  ): AudioAttachmentEntity {
    if (!attachment.isProtected) return attachment
    val oldEncFile = File(attachment.filePath)
    require(oldEncFile.exists() && oldEncFile.isFile) {
      "Encrypted audio file missing for attachment ${attachment.id}."
    }
    val packed = oldEncFile.readBytes()
    val bytesAad = CryptoEngine.buildAad(scope, targetId, "audio_bytes_${attachment.id}")
    val plainBytes = CryptoEngine.decryptBytes(dek, packed, bytesAad)
    val destFile =
      File(oldEncFile.parentFile, "aud_${attachment.id}_${System.nanoTime()}.m4a").apply {
        parentFile?.mkdirs()
        try {
          writeBytes(plainBytes)
        } finally {
          plainBytes.fill(0)
        }
      }
    stagedFilesOut.add(oldEncFile to destFile)

    val meta =
      attachment.encryptedMetadata?.let {
        decodeAudioMetadata(
          CryptoEngine.decryptString(
            dek,
            it,
            CryptoEngine.buildAad(scope, targetId, "audio_meta_${attachment.id}"),
          )
        )
      } ?: DecryptedAudioMetadata(attachment.displayName.ifBlank { "Recording" }, attachment.durationMs)

    return attachment.copy(
      displayName = meta.displayName,
      filePath = destFile.absolutePath,
      durationMs = meta.durationMs,
      isProtected = false,
      encryptedMetadata = null,
      encryptionVersion = 0,
      updatedAt = now,
    )
  }

  private fun encodeAudioMetadata(displayName: String, durationMs: Long): String {
    return JSONObject()
      .apply {
        put("displayName", displayName)
        put("durationMs", durationMs)
      }
      .toString()
  }

  private fun decodeAudioMetadata(raw: String): DecryptedAudioMetadata {
    val json = JSONObject(raw)
    val name = json.optString("displayName", "Recording").ifBlank { "Recording" }
    val duration = json.optLong("durationMs", 0L).coerceAtLeast(0L)
    return DecryptedAudioMetadata(displayName = name, durationMs = duration)
  }

  private fun encodeJournalMetadata(title: String, coverImagePath: String?): String {
    return JSONObject()
      .apply {
        put("title", title)
        if (!coverImagePath.isNullOrBlank()) {
          put("coverImagePath", coverImagePath)
        }
      }
      .toString()
  }

  private fun decodeJournalMetadata(raw: String): DecryptedJournalMetadata {
    val json = JSONObject(raw)
    val title = json.optString("title", "My Journal")
    val cover = json.optString("coverImagePath", "").takeIf { it.isNotBlank() }
    return DecryptedJournalMetadata(title = title, coverImagePath = cover)
  }
}
