package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import javax.crypto.Cipher

object BiometricAuthHelper {

  fun queryStrongBiometricCapability(context: Context): BiometricCapability {
    val hasFingerprintFeature =
      context.packageManager?.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) == true
    val manager = BiometricManager.from(context)
    val canStrong = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)

    if (!hasFingerprintFeature) {
      return BiometricCapability(
        isHardwarePresent = false,
        canAuthenticateStrong = false,
        statusMessage = "No fingerprint sensor is available on this device.",
        hasFingerprintHardware = false,
      )
    }

    @Suppress("DEPRECATION")
    val legacyFpManager =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        runCatching {
          ContextCompat.getSystemService(
            context,
            android.hardware.fingerprint.FingerprintManager::class.java,
          )
        }.getOrNull()
      } else {
        null
      }

    return when (canStrong) {
      BiometricManager.BIOMETRIC_SUCCESS -> {
        val fpEnrolled =
          if (legacyFpManager != null) {
            runCatching {
              legacyFpManager.isHardwareDetected && legacyFpManager.hasEnrolledFingerprints()
            }.getOrDefault(true)
          } else {
            true
          }
        if (fpEnrolled) {
          BiometricCapability(
            isHardwarePresent = true,
            canAuthenticateStrong = true,
            statusMessage = "Fingerprint unlock is ready (Android Keystore Class 3).",
            hasFingerprintHardware = true,
          )
        } else {
          BiometricCapability(
            isHardwarePresent = true,
            canAuthenticateStrong = false,
            statusMessage = "No fingerprint is enrolled in Android Settings yet.",
            hasFingerprintHardware = true,
          )
        }
      }
      BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
        BiometricCapability(
          isHardwarePresent = true,
          canAuthenticateStrong = false,
          statusMessage = "No fingerprint is enrolled in Android Settings yet.",
          hasFingerprintHardware = true,
        )
      BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
        BiometricCapability(
          isHardwarePresent = false,
          canAuthenticateStrong = false,
          statusMessage = "Fingerprint authentication hardware is unavailable.",
          hasFingerprintHardware = false,
        )
      BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
        BiometricCapability(
          isHardwarePresent = true,
          canAuthenticateStrong = false,
          statusMessage = "Fingerprint hardware is currently unavailable.",
          hasFingerprintHardware = true,
        )
      BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
        BiometricCapability(
          isHardwarePresent = true,
          canAuthenticateStrong = false,
          statusMessage = "A system security update is required before fingerprint unlock can be used.",
          hasFingerprintHardware = true,
        )
      else ->
        BiometricCapability(
          isHardwarePresent = false,
          canAuthenticateStrong = false,
          statusMessage = "Fingerprint authentication is unavailable on this device.",
          hasFingerprintHardware = hasFingerprintFeature,
        )
    }
  }

  fun queryDeviceCredentialCapability(context: Context): DeviceCredentialCapability {
    val km = ContextCompat.getSystemService(context, KeyguardManager::class.java)
    val isSecure =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        km?.isDeviceSecure == true
      } else {
        km?.isKeyguardSecure == true
      }
    return if (isSecure) {
      DeviceCredentialCapability(
        isDeviceSecure = true,
        statusMessage = "Android device PIN, Pattern, or Password is set up and ready.",
      )
    } else {
      DeviceCredentialCapability(
        isDeviceSecure = false,
        statusMessage = "No device screen lock (PIN, Pattern, or Password) is configured in Android Settings.",
      )
    }
  }

  fun authenticateWithCryptoObject(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    negativeButtonText: String,
    cipher: Cipher,
    onAuthenticated: (Cipher) -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {},
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt =
      BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            val unlockedCipher = result.cryptoObject?.cipher
            if (unlockedCipher != null) {
              onAuthenticated(unlockedCipher)
            } else {
              onError("Fingerprint cipher was not returned by Android Keystore.")
            }
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            if (
              errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                errorCode == BiometricPrompt.ERROR_CANCELED
            ) {
              onCancelled()
            } else {
              onError(errString.toString().ifBlank { "Fingerprint authentication failed." })
            }
          }

          override fun onAuthenticationFailed() {
            // BiometricPrompt handles retry feedback directly in the system sheet.
          }
        },
      )

    val promptInfo =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText(negativeButtonText)
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()

    prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
  }

  fun authenticateDeviceCredential(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    onAuthenticated: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {},
  ) {
    val capability = queryDeviceCredentialCapability(activity)
    if (!capability.isDeviceSecure) {
      onError(capability.statusMessage)
      return
    }

    val executor = ContextCompat.getMainExecutor(activity)
    val prompt =
      BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onAuthenticated()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            if (
              errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                errorCode == BiometricPrompt.ERROR_CANCELED
            ) {
              onCancelled()
            } else {
              onError(errString.toString().ifBlank { "Device credential verification failed." })
            }
          }
        },
      )

    val builder =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      builder.setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
      @Suppress("DEPRECATION")
      builder.setDeviceCredentialAllowed(true)
    }
    try {
      prompt.authenticate(builder.build())
    } catch (e: Exception) {
      onError(e.message ?: "Unable to start device credential verification.")
    }
  }
}
