package com.example.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.security.BiometricCapability
import com.example.security.CredentialValidator
import com.example.security.DeviceCredentialCapability
import com.example.security.ItemSecurityStatus
import com.example.security.OfflineRecoveryCode
import com.example.security.PrimaryAuthMethod
import com.example.security.UnlockOutcome
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SecretCredentialTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  keyboardType: KeyboardType,
  inputTestTag: String,
  toggleTestTag: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isError: Boolean = false,
  resetVisibilityKey: Any? = Unit,
  showContentDescription: String = "Show text",
  hideContentDescription: String = "Hide text",
) {
  var showSecret by remember(resetVisibilityKey) { mutableStateOf(false) }

  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label) },
    singleLine = true,
    enabled = enabled,
    isError = isError,
    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    visualTransformation =
      if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
    trailingIcon = {
      IconButton(
        onClick = { showSecret = !showSecret },
        modifier = Modifier.minimumInteractiveComponentSize().testTag(toggleTestTag),
      ) {
        Icon(
          imageVector =
            if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
          contentDescription =
            if (showSecret) hideContentDescription else showContentDescription,
        )
      }
    },
    modifier = modifier.fillMaxWidth().testTag(inputTestTag),
  )
}

private enum class RecoveryDialogStage {
  VERIFY_METHOD,
  RESET_CREDENTIAL,
  SHOW_NEW_RECOVERY_CODE,
}

private enum class RecoveryPatternStage {
  CREATE,
  CONFIRM,
}

@Composable
fun SecurityRecoveryDialog(
  scopeLabel: String,
  status: ItemSecurityStatus,
  biometricCapability: BiometricCapability,
  deviceCredentialCapability: DeviceCredentialCapability,
  isBusy: Boolean,
  errorMessage: String?,
  onVerifyRecoveryCode: suspend (String) -> UnlockOutcome,
  onVerifyBiometricRecovery: (onVerified: () -> Unit, onFailure: (String) -> Unit) -> Unit,
  onVerifyDeviceCredentialRecovery: (onVerified: () -> Unit, onFailure: (String) -> Unit) -> Unit,
  onResetPrimaryCredential: suspend (PrimaryAuthMethod, String) -> Result<String?>,
  onDismiss: () -> Unit,
) {
  val coroutineScope = rememberCoroutineScope()
  val clipboardManager = LocalClipboardManager.current
  var stage by remember { mutableStateOf(RecoveryDialogStage.VERIFY_METHOD) }
  var recoveryCodeInput by remember { mutableStateOf("") }
  var rotatedRecoveryCode by remember { mutableStateOf<String?>(null) }
  var copiedRotatedCode by remember { mutableStateOf(false) }
  var savedRotatedCodeConfirmed by remember { mutableStateOf(false) }
  var localError by remember { mutableStateOf<String?>(null) }
  var localBusy by remember { mutableStateOf(false) }
  var remainingRecoveryLockoutMs by remember(status.recoveryLockoutRemainingMs) {
    mutableStateOf(status.recoveryLockoutRemainingMs)
  }

  var newMethod by remember { mutableStateOf(PrimaryAuthMethod.PIN) }
  var newSecret by remember { mutableStateOf("") }
  var confirmSecret by remember { mutableStateOf("") }
  var resetPatternStage by remember { mutableStateOf(RecoveryPatternStage.CREATE) }
  var resetPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
  var confirmResetPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
  var patternResetNonce by remember { mutableIntStateOf(0) }

  LaunchedEffect(status.recoveryLockoutRemainingMs) {
    remainingRecoveryLockoutMs = status.recoveryLockoutRemainingMs
    while (remainingRecoveryLockoutMs > 0L) {
      delay(1_000L)
      remainingRecoveryLockoutMs = (remainingRecoveryLockoutMs - 1_000L).coerceAtLeast(0L)
    }
  }

  val hasRecoveryCode = status.recoveryCodeEnabled
  val hasFingerprint = status.biometricEnabled && biometricCapability.canAuthenticateStrong
  val hasDeviceCredential =
    status.deviceCredentialEnabled && deviceCredentialCapability.isDeviceSecure
  val anyRecoveryAvailable = hasRecoveryCode || hasFingerprint || hasDeviceCredential
  val busy = isBusy || localBusy
  val isRecoveryLockedOut = remainingRecoveryLockoutMs > 0L

  fun submitReset(method: PrimaryAuthMethod, secret: String) {
    coroutineScope.launch {
      localBusy = true
      localError = null
      val res = onResetPrimaryCredential(method, secret)
      localBusy = false
      res.onSuccess { newCode ->
        if (!newCode.isNullOrBlank()) {
          rotatedRecoveryCode = newCode
          savedRotatedCodeConfirmed = false
          copiedRotatedCode = false
          stage = RecoveryDialogStage.SHOW_NEW_RECOVERY_CODE
        } else {
          onDismiss()
        }
      }.onFailure { err ->
        localError = err.message ?: "Could not update lock credential."
      }
    }
  }

  AlertDialog(
    onDismissRequest = {
      if (!busy && stage != RecoveryDialogStage.SHOW_NEW_RECOVERY_CODE) onDismiss()
    },
    icon = {
      Icon(
        imageVector = Icons.Rounded.LockReset,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text =
          when (stage) {
            RecoveryDialogStage.VERIFY_METHOD -> "Recover $scopeLabel Access"
            RecoveryDialogStage.RESET_CREDENTIAL -> "Set New Lock Method"
            RecoveryDialogStage.SHOW_NEW_RECOVERY_CODE -> "Save Your New Recovery Code"
          }
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        when (stage) {
          RecoveryDialogStage.VERIFY_METHOD -> {
            if (!anyRecoveryAvailable) {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("recovery_unavailable_message"),
              ) {
                Text(
                  text =
                    "No offline recovery method is available on this device for this $scopeLabel. Because Minalog encrypts items exclusively offline without a server backdoor, protected content cannot be decrypted unless unlocked with the original credential.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(12.dp),
                )
              }
            } else {
              Text(
                text =
                  "Verify one of your configured offline recovery options below to reset your ${status.authMethod?.label ?: "lock credential"} without losing your encrypted data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              if (isRecoveryLockedOut) {
                val seconds = ((remainingRecoveryLockoutMs + 999L) / 1000L).coerceAtLeast(1L)
                Text(
                  text = "Too many invalid recovery code attempts. Try again in ${seconds}s.",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.error,
                  modifier = Modifier.testTag("recovery_lockout_message"),
                )
              }

              if (hasRecoveryCode) {
                Surface(
                  shape = MaterialTheme.shapes.medium,
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row {
                      Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = "Offline Recovery Code",
                        style = MaterialTheme.typography.titleSmall,
                      )
                    }
                    OutlinedTextField(
                      value = recoveryCodeInput,
                      onValueChange = { input ->
                        recoveryCodeInput = input.uppercase()
                        localError = null
                      },
                      label = { Text("XXXX-XXXX-XXXX-XXXX-XXXX") },
                      singleLine = true,
                      enabled = !busy && !isRecoveryLockedOut,
                      keyboardOptions =
                        KeyboardOptions(
                          capitalization = KeyboardCapitalization.Characters,
                          keyboardType = KeyboardType.Ascii,
                        ),
                      modifier = Modifier.fillMaxWidth().testTag("recovery_code_input"),
                    )
                    Button(
                      onClick = {
                        coroutineScope.launch {
                          localBusy = true
                          localError = null
                          when (val outcome = onVerifyRecoveryCode(recoveryCodeInput)) {
                            is UnlockOutcome.Success -> {
                              recoveryCodeInput = ""
                              localError = null
                              stage = RecoveryDialogStage.RESET_CREDENTIAL
                            }
                            is UnlockOutcome.InvalidCredential -> {
                              if (outcome.lockoutRemainingMs > 0L) {
                                remainingRecoveryLockoutMs = outcome.lockoutRemainingMs
                                val sec = ((outcome.lockoutRemainingMs + 999L) / 1000L).coerceAtLeast(1L)
                                localError = "Invalid recovery code. Wait ${sec}s before trying again."
                              } else {
                                localError = "Recovery code does not match (attempt ${outcome.failedAttempts})."
                              }
                            }
                            is UnlockOutcome.LockedOut -> {
                              remainingRecoveryLockoutMs = outcome.remainingMs
                              val sec = ((outcome.remainingMs + 999L) / 1000L).coerceAtLeast(1L)
                              localError = "Recovery locked. Wait ${sec}s before trying again."
                            }
                            is UnlockOutcome.Error -> localError = outcome.message
                            else -> localError = "Recovery code verification failed."
                          }
                          localBusy = false
                        }
                      },
                      enabled =
                        !busy &&
                          !isRecoveryLockedOut &&
                          OfflineRecoveryCode.isValidFormat(recoveryCodeInput),
                      modifier = Modifier.fillMaxWidth().testTag("recovery_code_submit_button"),
                    ) {
                      if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                      } else {
                        Text("Verify Recovery Code")
                      }
                    }
                  }
                }
              }

              if (hasFingerprint) {
                OutlinedButton(
                  onClick = {
                    localError = null
                    onVerifyBiometricRecovery(
                      { stage = RecoveryDialogStage.RESET_CREDENTIAL },
                      { msg -> localError = msg },
                    )
                  },
                  enabled = !busy,
                  modifier = Modifier.fillMaxWidth().testTag("recovery_biometric_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Verify with Fingerprint")
                }
              }

              if (hasDeviceCredential) {
                OutlinedButton(
                  onClick = {
                    localError = null
                    onVerifyDeviceCredentialRecovery(
                      { stage = RecoveryDialogStage.RESET_CREDENTIAL },
                      { msg -> localError = msg },
                    )
                  },
                  enabled = !busy,
                  modifier = Modifier.fillMaxWidth().testTag("recovery_device_credential_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PhonelinkLock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Verify with Device Screen Lock")
                }
              }
            }
          }

          RecoveryDialogStage.RESET_CREDENTIAL -> {
            Text(
              text =
                "Verified! Choose a new PIN, Password, or Pattern. Your existing encrypted notes and media remain intact.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              PrimaryAuthMethod.entries.forEach { method ->
                FilterChip(
                  selected = newMethod == method,
                  onClick = {
                    newMethod = method
                    newSecret = ""
                    confirmSecret = ""
                    resetPatternStage = RecoveryPatternStage.CREATE
                    resetPattern = emptyList()
                    confirmResetPattern = emptyList()
                    patternResetNonce++
                    localError = null
                  },
                  label = { Text(method.label) },
                  modifier = Modifier.testTag("recovery_reset_method_${method.name.lowercase()}"),
                )
              }
            }

            when (newMethod) {
              PrimaryAuthMethod.PIN -> {
                SecretCredentialTextField(
                  value = newSecret,
                  onValueChange = {
                    newSecret = it.filter { ch -> ch.isDigit() }
                    localError = null
                  },
                  label = "New PIN",
                  keyboardType = KeyboardType.NumberPassword,
                  inputTestTag = "recovery_new_pin",
                  toggleTestTag = "recovery_new_pin_visibility_toggle",
                  enabled = !busy,
                  resetVisibilityKey = newMethod,
                  showContentDescription = "Show new PIN",
                  hideContentDescription = "Hide new PIN",
                )
                SecretCredentialTextField(
                  value = confirmSecret,
                  onValueChange = {
                    confirmSecret = it.filter { ch -> ch.isDigit() }
                    localError = null
                  },
                  label = "Confirm new PIN",
                  keyboardType = KeyboardType.NumberPassword,
                  inputTestTag = "recovery_confirm_pin",
                  toggleTestTag = "recovery_confirm_pin_visibility_toggle",
                  enabled = !busy,
                  resetVisibilityKey = newMethod,
                  showContentDescription = "Show confirm PIN",
                  hideContentDescription = "Hide confirm PIN",
                )
              }
              PrimaryAuthMethod.PASSWORD -> {
                SecretCredentialTextField(
                  value = newSecret,
                  onValueChange = {
                    newSecret = it
                    localError = null
                  },
                  label = "New password",
                  keyboardType = KeyboardType.Password,
                  inputTestTag = "recovery_new_password",
                  toggleTestTag = "recovery_new_password_visibility_toggle",
                  enabled = !busy,
                  resetVisibilityKey = newMethod,
                  showContentDescription = "Show new password",
                  hideContentDescription = "Hide new password",
                )
                SecretCredentialTextField(
                  value = confirmSecret,
                  onValueChange = {
                    confirmSecret = it
                    localError = null
                  },
                  label = "Confirm new password",
                  keyboardType = KeyboardType.Password,
                  inputTestTag = "recovery_confirm_password",
                  toggleTestTag = "recovery_confirm_password_visibility_toggle",
                  enabled = !busy,
                  resetVisibilityKey = newMethod,
                  showContentDescription = "Show confirm password",
                  hideContentDescription = "Hide confirm password",
                )
              }
              PrimaryAuthMethod.PATTERN -> {
                when (resetPatternStage) {
                  RecoveryPatternStage.CREATE -> {
                    key("recovery_pattern_create") {
                      Text(
                        text = "Step 1 of 2 • Create New Pattern",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                      PatternLockPad(
                        selectedNodes = resetPattern,
                        onNodesChanged = {
                          resetPattern = it
                          if (it.isNotEmpty()) localError = null
                        },
                        onPatternCompleted = { completed ->
                          val raw = completed.joinToString("-")
                          val err = CredentialValidator.validate(PrimaryAuthMethod.PATTERN, raw)
                          if (err != null) {
                            localError = err
                            resetPattern = emptyList()
                            patternResetNonce++
                          } else {
                            resetPattern = completed
                            confirmResetPattern = emptyList()
                            patternResetNonce++
                            localError = null
                            resetPatternStage = RecoveryPatternStage.CONFIRM
                          }
                        },
                        onPatternCancelled = {
                          resetPattern = emptyList()
                          patternResetNonce++
                        },
                        enabled = !busy,
                        resetTrigger = patternResetNonce,
                        tagPrefix = "recovery_reset_pattern",
                      )
                    }
                  }
                  RecoveryPatternStage.CONFIRM -> {
                    key("recovery_pattern_confirm") {
                      Text(
                        text = "Step 2 of 2 • Confirm New Pattern",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                      PatternLockPad(
                        selectedNodes = confirmResetPattern,
                        onNodesChanged = {
                          confirmResetPattern = it
                          if (it.isNotEmpty()) localError = null
                        },
                        onPatternCompleted = { completed ->
                          if (completed != resetPattern) {
                            localError = "Patterns do not match. Draw your new pattern again."
                            confirmResetPattern = emptyList()
                            patternResetNonce++
                          } else {
                            submitReset(PrimaryAuthMethod.PATTERN, resetPattern.joinToString("-"))
                          }
                        },
                        onPatternCancelled = {
                          confirmResetPattern = emptyList()
                          patternResetNonce++
                        },
                        enabled = !busy,
                        resetTrigger = patternResetNonce,
                        tagPrefix = "recovery_reset_confirm_pattern",
                      )
                      OutlinedButton(
                        onClick = {
                          resetPattern = emptyList()
                          confirmResetPattern = emptyList()
                          patternResetNonce++
                          localError = null
                          resetPatternStage = RecoveryPatternStage.CREATE
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().testTag("recovery_reset_pattern_restart"),
                      ) {
                        Text("Create Different Pattern")
                      }
                    }
                  }
                }
              }
            }
          }
          RecoveryDialogStage.SHOW_NEW_RECOVERY_CODE -> {
            Text(
              text =
                "Your previous recovery code has been invalidated for security. Save this brand-new replacement code somewhere safe offline — it is shown only once.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
              modifier = Modifier.fillMaxWidth().testTag("rotated_recovery_code_card"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = rotatedRecoveryCode.orEmpty(),
                  style =
                    MaterialTheme.typography.titleMedium.copy(
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.Bold,
                    ),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.testTag("rotated_recovery_code_text"),
                )
                OutlinedButton(
                  onClick = {
                    val code = rotatedRecoveryCode ?: return@OutlinedButton
                    clipboardManager.setText(AnnotatedString(code))
                    copiedRotatedCode = true
                  },
                  modifier = Modifier.testTag("copy_rotated_recovery_code_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(if (copiedRotatedCode) "Copied!" else "Copy Recovery Code")
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = savedRotatedCodeConfirmed,
                onCheckedChange = { savedRotatedCodeConfirmed = it },
                modifier = Modifier.testTag("rotated_recovery_saved_checkbox"),
              )
              Text(
                text = "I have saved my new recovery code offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        val combinedError = localError ?: errorMessage
        if (!combinedError.isNullOrBlank()) {
          Text(
            text = combinedError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("recovery_error_text"),
          )
        }
      }
    },
    confirmButton = {
      when {
        stage == RecoveryDialogStage.RESET_CREDENTIAL && newMethod != PrimaryAuthMethod.PATTERN -> {
          Button(
            onClick = {
              val err = CredentialValidator.validate(newMethod, newSecret)
              if (err != null) {
                localError = err
                return@Button
              }
              if (newSecret != confirmSecret) {
                localError = "${newMethod.label} entries do not match."
                return@Button
              }
              submitReset(newMethod, newSecret)
            },
            enabled = !busy,
            modifier = Modifier.testTag("recovery_reset_confirm_button"),
          ) {
            if (busy) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Text("Save New ${newMethod.label}")
            }
          }
        }
        stage == RecoveryDialogStage.SHOW_NEW_RECOVERY_CODE -> {
          Button(
            onClick = {
              rotatedRecoveryCode = null
              onDismiss()
            },
            enabled = savedRotatedCodeConfirmed,
            modifier = Modifier.testTag("rotated_recovery_done_button"),
          ) {
            Text("Done")
          }
        }
      }
    },
    dismissButton = {
      if (stage != RecoveryDialogStage.SHOW_NEW_RECOVERY_CODE) {
        TextButton(
          onClick = onDismiss,
          enabled = !busy,
          modifier = Modifier.testTag("recovery_dismiss_button"),
        ) {
          Text(if (stage == RecoveryDialogStage.RESET_CREDENTIAL) "Keep Unlocked" else "Cancel")
        }
      }
    },
  )
}
