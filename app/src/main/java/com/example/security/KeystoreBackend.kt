package com.example.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

data class BiometricCipherInitResult(
  val cipher: Cipher?,
  val hardwareBacked: Boolean,
  val permanentlyInvalidated: Boolean = false,
  val errorMessage: String? = null,
)

interface KeystoreBackend {
  fun generateBiometricBoundKey(alias: String): Boolean

  fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult

  fun createBiometricDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult

  fun generateDeviceCredentialBoundKey(alias: String): Boolean = false

  fun createDeviceCredentialEncryptCipher(alias: String): BiometricCipherInitResult =
    BiometricCipherInitResult(
      cipher = null,
      hardwareBacked = false,
      errorMessage = "Device credential key unsupported.",
    )

  fun createDeviceCredentialDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult =
    BiometricCipherInitResult(
      cipher = null,
      hardwareBacked = false,
      errorMessage = "Device credential key unsupported.",
    )

  fun deleteKey(alias: String)
}

class AndroidKeystoreBackend : KeystoreBackend {

  override fun generateBiometricBoundKey(alias: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
    return Api23KeystoreHelper.generateBiometricBoundKey(alias)
  }

  override fun generateDeviceCredentialBoundKey(alias: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
    return Api23KeystoreHelper.generateDeviceCredentialBoundKey(alias)
  }

  override fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
      return BiometricCipherInitResult(
        cipher = null,
        hardwareBacked = false,
        errorMessage = "Fingerprint keystore keys require Android 6.0 or higher.",
      )
    }
    return Api23KeystoreHelper.createEncryptCipherInternal(alias, "Biometric key is missing.")
  }

  override fun createBiometricDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
      return BiometricCipherInitResult(
        cipher = null,
        hardwareBacked = false,
        errorMessage = "Fingerprint keystore keys require Android 6.0 or higher.",
      )
    }
    return Api23KeystoreHelper.createDecryptCipherInternal(
      alias = alias,
      iv = iv,
      missingMessage = "Biometric key is no longer present.",
      invalidatedMessage = "Biometric key was invalidated after fingerprint changes.",
    )
  }

  override fun createDeviceCredentialEncryptCipher(alias: String): BiometricCipherInitResult {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
      return BiometricCipherInitResult(
        cipher = null,
        hardwareBacked = false,
        errorMessage = "Device credential keys require Android 6.0 or higher.",
      )
    }
    return Api23KeystoreHelper.createEncryptCipherInternal(
      alias = alias,
      missingMessage = "Device credential recovery key is missing.",
    )
  }

  override fun createDeviceCredentialDecryptCipher(
    alias: String,
    iv: ByteArray,
  ): BiometricCipherInitResult {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
      return BiometricCipherInitResult(
        cipher = null,
        hardwareBacked = false,
        errorMessage = "Device credential keys require Android 6.0 or higher.",
      )
    }
    return Api23KeystoreHelper.createDecryptCipherInternal(
      alias = alias,
      iv = iv,
      missingMessage = "Device credential recovery key is no longer present.",
      invalidatedMessage = "Device lock changed; device credential recovery was reset.",
    )
  }

  override fun deleteKey(alias: String) {
    runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (keyStore.containsAlias(alias)) {
        keyStore.deleteEntry(alias)
      }
    }
  }

  @RequiresApi(Build.VERSION_CODES.M)
  private object Api23KeystoreHelper {
    fun generateBiometricBoundKey(alias: String): Boolean {
      return runCatching {
          val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
          if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
          }
          val keyGenerator =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
          val builder =
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
              )
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setKeySize(256)
              .setUserAuthenticationRequired(true)

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setInvalidatedByBiometricEnrollment(true)
          }
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
          } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
          }

          keyGenerator.init(builder.build())
          val secretKey = keyGenerator.generateKey()
          isKeyHardwareBacked(secretKey)
        }
        .getOrDefault(false)
    }

    fun generateDeviceCredentialBoundKey(alias: String): Boolean {
      return runCatching {
          val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
          if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
          }
          val keyGenerator =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
          val builder =
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
              )
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setKeySize(256)
              .setUserAuthenticationRequired(true)

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
              DEVICE_CREDENTIAL_VALIDITY_SECONDS,
              KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
          } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(DEVICE_CREDENTIAL_VALIDITY_SECONDS)
          }

          keyGenerator.init(builder.build())
          keyGenerator.generateKey()
          true
        }
        .getOrDefault(false)
    }

    fun createEncryptCipherInternal(
      alias: String,
      missingMessage: String,
    ): BiometricCipherInitResult {
      return try {
        val secretKey =
          loadKey(alias)
            ?: return BiometricCipherInitResult(
              cipher = null,
              hardwareBacked = false,
              errorMessage = missingMessage,
            )
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        BiometricCipherInitResult(
          cipher = cipher,
          hardwareBacked = isKeyHardwareBacked(secretKey),
        )
      } catch (_: KeyPermanentlyInvalidatedException) {
        BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          permanentlyInvalidated = true,
          errorMessage = "Device authentication enrollment changed on this device.",
        )
      } catch (_: UserNotAuthenticatedException) {
        BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "Please verify your device screen lock to continue.",
        )
      } catch (e: Exception) {
        BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = e.message ?: "Unable to initialize secure encryption.",
        )
      }
    }

    fun createDecryptCipherInternal(
      alias: String,
      iv: ByteArray,
      missingMessage: String,
      invalidatedMessage: String,
    ): BiometricCipherInitResult {
      return try {
        val secretKey =
          loadKey(alias)
            ?: return BiometricCipherInitResult(
              cipher = null,
              hardwareBacked = false,
              permanentlyInvalidated = true,
              errorMessage = missingMessage,
            )
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        BiometricCipherInitResult(
          cipher = cipher,
          hardwareBacked = isKeyHardwareBacked(secretKey),
        )
      } catch (_: KeyPermanentlyInvalidatedException) {
        BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          permanentlyInvalidated = true,
          errorMessage = invalidatedMessage,
        )
      } catch (_: UserNotAuthenticatedException) {
        BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "Device authentication verification expired or was not completed.",
        )
      } catch (e: Exception) {
        BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = e.message ?: "Unable to initialize secure decryption.",
        )
      }
    }

    private fun loadKey(alias: String): SecretKey? {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      return keyStore.getKey(alias, null) as? SecretKey
    }

    private fun isKeyHardwareBacked(secretKey: SecretKey): Boolean {
      return runCatching {
          val factory = SecretKeyFactory.getInstance(secretKey.algorithm, ANDROID_KEYSTORE)
          val keyInfo = factory.getKeySpec(secretKey, KeyInfo::class.java) as KeyInfo
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
              keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
          } else {
            KeyInfo::class.java.getMethod("isInsideSecurityHardware").invoke(keyInfo) as? Boolean
              ?: false
          }
        }
        .getOrDefault(false)
    }
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val DEVICE_CREDENTIAL_VALIDITY_SECONDS = 15
  }
}
