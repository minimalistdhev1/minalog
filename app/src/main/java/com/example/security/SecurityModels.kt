package com.example.security

import java.security.SecureRandom

enum class ProtectedScope {
  NOTE,
  JOURNAL,
}

enum class PrimaryAuthMethod(val label: String, val helperText: String) {
  PIN("PIN", "At least 4 numeric digits"),
  PATTERN("Pattern", "Connect at least 4 dots on the 3×3 grid"),
  PASSWORD("Password", "At least 6 characters");

  companion object {
    fun fromStoredName(raw: String?): PrimaryAuthMethod =
      entries.firstOrNull { it.name == raw } ?: PIN
  }
}

data class KdfParams(
  val algorithm: String = "ARGON2ID_V1",
  val memoryKiB: Int = 16_384,
  val iterations: Int = 3,
  val parallelism: Int = 1,
  val hashLengthBytes: Int = 32,
)

data class BiometricCapability(
  val isHardwarePresent: Boolean,
  val canAuthenticateStrong: Boolean,
  val statusMessage: String,
  val hasFingerprintHardware: Boolean = isHardwarePresent,
)

data class DeviceCredentialCapability(
  val isDeviceSecure: Boolean,
  val statusMessage: String,
)

data class ItemSecurityStatus(
  val isProtected: Boolean = false,
  val authMethod: PrimaryAuthMethod? = null,
  val biometricEnabled: Boolean = false,
  val hardwareBackedReported: Boolean = false,
  val failedAttempts: Int = 0,
  val lockoutRemainingMs: Long = 0L,
  val isUnlockedInSession: Boolean = false,
  val recoveryCodeEnabled: Boolean = false,
  val deviceCredentialEnabled: Boolean = false,
  val recoveryFailedAttempts: Int = 0,
  val recoveryLockoutRemainingMs: Long = 0L,
)

data class ProtectedItemOverview(
  val scope: ProtectedScope,
  val targetId: Long,
  val authMethod: PrimaryAuthMethod,
  val biometricEnabled: Boolean,
  val deviceCredentialEnabled: Boolean,
  val recoveryCodeEnabled: Boolean,
  val isUnlockedInSession: Boolean,
)

sealed interface UnlockOutcome {
  data class Success(val unlockedViaBiometric: Boolean) : UnlockOutcome

  data class InvalidCredential(
    val failedAttempts: Int,
    val lockoutRemainingMs: Long,
  ) : UnlockOutcome

  data class LockedOut(val remainingMs: Long) : UnlockOutcome

  data object BiometricKeyInvalidated : UnlockOutcome

  data class BiometricUnavailable(val message: String) : UnlockOutcome

  data class Error(val message: String) : UnlockOutcome
}

data class DecryptedNoteContent(
  val title: String,
  val content: String,
)

data class DecryptedJournalMetadata(
  val title: String,
  val coverImagePath: String?,
)

data class DecryptedJournalPageContent(
  val title: String,
  val content: String,
)

data class DecryptedAudioMetadata(
  val displayName: String,
  val durationMs: Long,
)

object OfflineRecoveryCode {
  private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
  private const val CODE_LENGTH = 20
  private const val GROUP_SIZE = 4
  private val secureRandom = SecureRandom()

  fun generate(): String {
    val chars = CharArray(CODE_LENGTH) { ALPHABET[secureRandom.nextInt(ALPHABET.length)] }
    return StringBuilder(CODE_LENGTH + 4)
      .apply {
        chars.forEachIndexed { index, ch ->
          if (index > 0 && index % GROUP_SIZE == 0) append('-')
          append(ch)
        }
      }
      .toString()
  }

  fun normalizeRaw(rawInput: String): String {
    val canonical =
      rawInput
        .uppercase()
        .filter { it.isLetterOrDigit() }
    return "recovery:$canonical"
  }

  fun isValidFormat(rawInput: String): Boolean {
    val canonical = rawInput.uppercase().filter { it.isLetterOrDigit() }
    return canonical.length >= 16
  }
}

object CredentialValidator {

  fun validate(method: PrimaryAuthMethod, rawInput: String): String? {
    return when (method) {
      PrimaryAuthMethod.PIN -> {
        if (rawInput.length < 4 || !rawInput.all { it.isDigit() }) {
          "PIN must contain at least 4 digits."
        } else {
          null
        }
      }
      PrimaryAuthMethod.PATTERN -> {
        val nodes = parsePatternNodes(rawInput)
        if (nodes.size < 4 || nodes.distinct().size != nodes.size || nodes.any { it !in 0..8 }) {
          "Pattern must connect at least 4 distinct dots."
        } else {
          null
        }
      }
      PrimaryAuthMethod.PASSWORD -> {
        if (rawInput.isBlank() || rawInput.length < 6) {
          "Password must be at least 6 characters."
        } else {
          null
        }
      }
    }
  }

  fun normalizeCredential(method: PrimaryAuthMethod, rawInput: String): String {
    return when (method) {
      PrimaryAuthMethod.PIN -> "pin:${rawInput.trim()}"
      PrimaryAuthMethod.PATTERN -> {
        val nodes = parsePatternNodes(rawInput)
        "pattern:${nodes.joinToString("-")}"
      }
      PrimaryAuthMethod.PASSWORD -> "password:$rawInput"
    }
  }

  fun parsePatternNodes(rawInput: String): List<Int> {
    if (rawInput.isBlank()) return emptyList()
    return rawInput
      .split("-", ",", " ")
      .mapNotNull { token -> token.trim().toIntOrNull() }
  }
}
