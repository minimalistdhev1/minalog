package com.example.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.BiometricCapability
import com.example.security.CredentialValidator
import com.example.security.DeviceCredentialCapability
import com.example.security.ItemSecurityStatus
import com.example.security.OfflineRecoveryCode
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedScope
import kotlinx.coroutines.delay

@Composable
fun SecurityDisclosureDialog(
  scopeLabel: String,
  onContinue: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Shield,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Encrypt & Protect $scopeLabel") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.security_encrypt_disclosure, scopeLabel),
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text =
            "• There is no online account or cloud recovery server.\n• During setup, Minalog creates a unique Offline Recovery Code you can save, and lets you enable Fingerprint or Device Screen Lock fallback.\n• Uninstalling the app or clearing app data permanently deletes locally stored encrypted records.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onContinue,
        modifier = Modifier.testTag("security_disclosure_continue"),
      ) {
        Text("I Understand, Continue")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("security_disclosure_cancel"),
      ) {
        Text("Cancel")
      }
    },
  )
}

private enum class PatternSetupStage {
  CREATE,
  CONFIRM,
}

@Composable
fun ProtectionSetupDialog(
  title: String,
  biometricCapability: BiometricCapability,
  deviceCredentialCapability: DeviceCredentialCapability = DeviceCredentialCapability(false, ""),
  allowBiometricToggle: Boolean = true,
  isBusy: Boolean = false,
  errorMessage: String? = null,
  onConfirm: (
    PrimaryAuthMethod,
    String,
    enableBiometric: Boolean,
    enableDeviceCredential: Boolean,
    recoveryCode: String,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  var selectedMethod by remember { mutableStateOf(PrimaryAuthMethod.PIN) }
  var primarySecret by remember { mutableStateOf("") }
  var confirmSecret by remember { mutableStateOf("") }
  var patternStage by remember { mutableStateOf(PatternSetupStage.CREATE) }
  var patternNodes by remember { mutableStateOf<List<Int>>(emptyList()) }
  var confirmPatternNodes by remember { mutableStateOf<List<Int>>(emptyList()) }
  var patternResetNonce by remember { mutableIntStateOf(0) }
  var enableBiometric by remember { mutableStateOf(false) }
  var enableDeviceCredential by remember {
    mutableStateOf(deviceCredentialCapability.isDeviceSecure)
  }
  var showRecoveryCodeStage by remember { mutableStateOf(false) }
  var confirmedPrimaryCredential by remember { mutableStateOf("") }
  val generatedRecoveryCode = remember { OfflineRecoveryCode.generate() }
  var hasSavedRecoveryCode by remember { mutableStateOf(false) }
  var copiedFeedback by remember { mutableStateOf(false) }
  var localError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text(
        if (showRecoveryCodeStage) "Save Offline Recovery Code" else title
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (showRecoveryCodeStage) {
          Text(
            text =
              "Save this recovery code somewhere safe. It is shown only once and lets you unlock and reset a forgotten PIN, Password, or Pattern completely offline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = generatedRecoveryCode,
                style =
                  MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("recovery_code_display"),
              )
              OutlinedButton(
                onClick = {
                  clipboardManager.setText(AnnotatedString(generatedRecoveryCode))
                  copiedFeedback = true
                },
                modifier = Modifier.fillMaxWidth().testTag("setup_copy_recovery_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (copiedFeedback) "Copied to Clipboard" else "Copy Recovery Code")
              }
            }
          }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(enabled = !isBusy) {
                  hasSavedRecoveryCode = !hasSavedRecoveryCode
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = hasSavedRecoveryCode,
              onCheckedChange = { hasSavedRecoveryCode = it },
              enabled = !isBusy,
              modifier = Modifier.testTag("setup_recovery_saved_checkbox"),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "I have saved this recovery code",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          val stageError = localError ?: errorMessage
          if (!stageError.isNullOrBlank()) {
            Text(
              text = stageError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.testTag("setup_error_text"),
            )
          }
        } else {
          val isPatternConfirmStage =
            selectedMethod == PrimaryAuthMethod.PATTERN && patternStage == PatternSetupStage.CONFIRM
          if (!isPatternConfirmStage) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              PrimaryAuthMethod.entries.forEach { method ->
                FilterChip(
                  selected = selectedMethod == method,
                  onClick = {
                    selectedMethod = method
                    primarySecret = ""
                    confirmSecret = ""
                    patternStage = PatternSetupStage.CREATE
                    patternNodes = emptyList()
                    confirmPatternNodes = emptyList()
                    patternResetNonce++
                    localError = null
                  },
                  label = { Text(method.label) },
                  modifier = Modifier.testTag("setup_method_${method.name.lowercase()}"),
                )
              }
            }

            if (selectedMethod != PrimaryAuthMethod.PATTERN) {
              Text(
                text = selectedMethod.helperText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          when (selectedMethod) {
            PrimaryAuthMethod.PIN -> {
              SecretCredentialTextField(
                value = primarySecret,
                onValueChange = { input ->
                  primarySecret = input.filter { it.isDigit() }
                  localError = null
                },
                label = "Enter PIN",
                keyboardType = KeyboardType.NumberPassword,
                inputTestTag = "setup_pin_input",
                toggleTestTag = "setup_pin_visibility_toggle",
                enabled = !isBusy,
                resetVisibilityKey = selectedMethod,
                showContentDescription = "Show PIN",
                hideContentDescription = "Hide PIN",
              )
              SecretCredentialTextField(
                value = confirmSecret,
                onValueChange = { input ->
                  confirmSecret = input.filter { it.isDigit() }
                  localError = null
                },
                label = "Confirm PIN",
                keyboardType = KeyboardType.NumberPassword,
                inputTestTag = "setup_pin_confirm",
                toggleTestTag = "setup_pin_confirm_visibility_toggle",
                enabled = !isBusy,
                resetVisibilityKey = selectedMethod,
                showContentDescription = "Show confirm PIN",
                hideContentDescription = "Hide confirm PIN",
              )
            }
            PrimaryAuthMethod.PASSWORD -> {
              SecretCredentialTextField(
                value = primarySecret,
                onValueChange = {
                  primarySecret = it
                  localError = null
                },
                label = "Enter password",
                keyboardType = KeyboardType.Password,
                inputTestTag = "setup_password_input",
                toggleTestTag = "setup_password_visibility_toggle",
                enabled = !isBusy,
                resetVisibilityKey = selectedMethod,
                showContentDescription = "Show password",
                hideContentDescription = "Hide password",
              )
              SecretCredentialTextField(
                value = confirmSecret,
                onValueChange = {
                  confirmSecret = it
                  localError = null
                },
                label = "Confirm password",
                keyboardType = KeyboardType.Password,
                inputTestTag = "setup_password_confirm",
                toggleTestTag = "setup_password_confirm_visibility_toggle",
                enabled = !isBusy,
                resetVisibilityKey = selectedMethod,
                showContentDescription = "Show confirm password",
                hideContentDescription = "Hide confirm password",
              )
            }
            PrimaryAuthMethod.PATTERN -> {
              when (patternStage) {
                PatternSetupStage.CREATE -> {
                  key("setup_pattern_create") {
                    Text(
                      text = "Step 1 of 2 • Create Pattern",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.testTag("pattern_setup_stage_title"),
                    )
                    Text(
                      text =
                        "Touch any dot and drag continuously across at least 4 dots, then lift your finger.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val createError = localError ?: errorMessage
                    if (!createError.isNullOrBlank()) {
                      Text(
                        text = createError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("setup_error_text"),
                      )
                    }
                    PatternLockPad(
                      selectedNodes = patternNodes,
                      onNodesChanged = { nodes ->
                        patternNodes = nodes
                        if (nodes.isNotEmpty()) {
                          localError = null
                        }
                      },
                      onPatternCompleted = { completed ->
                        val raw = completed.joinToString("-")
                        val validation =
                          CredentialValidator.validate(PrimaryAuthMethod.PATTERN, raw)
                        if (validation != null) {
                          localError = validation
                          patternNodes = emptyList()
                          patternResetNonce++
                        } else {
                          patternNodes = completed
                          confirmPatternNodes = emptyList()
                          patternResetNonce++
                          localError = null
                          patternStage = PatternSetupStage.CONFIRM
                        }
                      },
                      onPatternCancelled = {
                        patternNodes = emptyList()
                        patternResetNonce++
                      },
                      enabled = !isBusy,
                      resetTrigger = patternResetNonce,
                      tagPrefix = "setup_pattern_first",
                    )
                  }
                }

                PatternSetupStage.CONFIRM -> {
                  key("setup_pattern_confirm") {
                    Text(
                      text = "Step 2 of 2 • Confirm Pattern",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.testTag("pattern_setup_stage_title"),
                    )
                    Text(
                      text = "Draw your pattern again to confirm.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val confirmError = localError ?: errorMessage
                    if (!confirmError.isNullOrBlank()) {
                      Text(
                        text = confirmError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("setup_error_text"),
                      )
                    }
                    PatternLockPad(
                      selectedNodes = confirmPatternNodes,
                      onNodesChanged = { nodes ->
                        confirmPatternNodes = nodes
                        if (nodes.isNotEmpty()) {
                          localError = null
                        }
                      },
                      onPatternCompleted = { completed ->
                        if (completed != patternNodes) {
                          localError = "Patterns do not match. Draw your pattern again."
                          confirmPatternNodes = emptyList()
                          patternResetNonce++
                        } else {
                          val rawPattern = patternNodes.joinToString("-")
                          val validation =
                            CredentialValidator.validate(PrimaryAuthMethod.PATTERN, rawPattern)
                          if (validation != null) {
                            localError = validation
                            confirmPatternNodes = emptyList()
                            patternResetNonce++
                          } else {
                            localError = null
                            confirmedPrimaryCredential = rawPattern
                            showRecoveryCodeStage = true
                          }
                        }
                      },
                      onPatternCancelled = {
                        confirmPatternNodes = emptyList()
                        patternResetNonce++
                      },
                      enabled = !isBusy,
                      resetTrigger = patternResetNonce,
                      tagPrefix = "setup_pattern_confirm",
                    )
                    OutlinedButton(
                      onClick = {
                        patternNodes = emptyList()
                        confirmPatternNodes = emptyList()
                        patternResetNonce++
                        localError = null
                        patternStage = PatternSetupStage.CREATE
                      },
                      enabled = !isBusy,
                      modifier = Modifier.fillMaxWidth().testTag("setup_pattern_restart_button"),
                    ) {
                      Text("Create Different Pattern")
                    }
                  }
                }
              }
            }
          }

          if (allowBiometricToggle && !isPatternConfirmStage) {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = "Also allow Fingerprint unlock",
                    style = MaterialTheme.typography.labelLarge,
                  )
                  Text(
                    text =
                      if (biometricCapability.canAuthenticateStrong) {
                        "Strong Class 3 fingerprint backed by Android Keystore. Can also assist with offline recovery."
                      } else {
                        biometricCapability.statusMessage
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = enableBiometric && biometricCapability.canAuthenticateStrong,
                  onCheckedChange = { enableBiometric = it },
                  enabled = biometricCapability.canAuthenticateStrong && !isBusy,
                  modifier = Modifier.testTag("setup_biometric_switch"),
                )
              }
            }

            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = "Device screen lock recovery",
                    style = MaterialTheme.typography.labelLarge,
                  )
                  Text(
                    text =
                      if (deviceCredentialCapability.isDeviceSecure) {
                        "Allow your Android PIN, Pattern, or Password to recover forgotten access locally."
                      } else {
                        deviceCredentialCapability.statusMessage
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = enableDeviceCredential && deviceCredentialCapability.isDeviceSecure,
                  onCheckedChange = { enableDeviceCredential = it },
                  enabled = deviceCredentialCapability.isDeviceSecure && !isBusy,
                  modifier = Modifier.testTag("setup_device_credential_switch"),
                )
              }
            }
          }

          val displayError = localError ?: errorMessage
          if (selectedMethod != PrimaryAuthMethod.PATTERN && !displayError.isNullOrBlank()) {
            Text(
              text = displayError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.testTag("setup_error_text"),
            )
          }
        }
      }
    },
    confirmButton = {
      if (showRecoveryCodeStage) {
        Button(
          onClick = {
            onConfirm(
              selectedMethod,
              confirmedPrimaryCredential,
              allowBiometricToggle && biometricCapability.canAuthenticateStrong && enableBiometric,
              allowBiometricToggle &&
                deviceCredentialCapability.isDeviceSecure &&
                enableDeviceCredential,
              generatedRecoveryCode,
            )
          },
          enabled = !isBusy && hasSavedRecoveryCode,
          modifier = Modifier.testTag("setup_confirm_button"),
        ) {
          if (isBusy) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Text("Protect")
          }
        }
      } else if (selectedMethod != PrimaryAuthMethod.PATTERN) {
        Button(
          onClick = {
            val validation = CredentialValidator.validate(selectedMethod, primarySecret)
            if (validation != null) {
              localError = validation
              return@Button
            }
            if (primarySecret != confirmSecret) {
              localError = "${selectedMethod.label} entries do not match."
              return@Button
            }
            confirmedPrimaryCredential = primarySecret
            localError = null
            showRecoveryCodeStage = true
          },
          enabled = !isBusy,
          modifier = Modifier.testTag("setup_next_button"),
        ) {
          Text("Continue")
        }
      } else if (isBusy) {
        Button(onClick = {}, enabled = false, modifier = Modifier.testTag("setup_confirm_button")) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !isBusy,
        modifier = Modifier.testTag("setup_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ChangeAuthMethodDialog(
  currentMethod: PrimaryAuthMethod,
  isBusy: Boolean = false,
  errorMessage: String? = null,
  onConfirm: (currentCredential: String, newMethod: PrimaryAuthMethod, newCredential: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var currentSecret by remember { mutableStateOf("") }
  var currentPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
  var currentPatternResetNonce by remember { mutableIntStateOf(0) }
  var newMethod by remember { mutableStateOf(PrimaryAuthMethod.PIN) }
  var newSecret by remember { mutableStateOf("") }
  var confirmNewSecret by remember { mutableStateOf("") }
  var newPatternStage by remember { mutableStateOf(PatternSetupStage.CREATE) }
  var newPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
  var confirmNewPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
  var newPatternResetNonce by remember { mutableIntStateOf(0) }
  var localError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = { Text("Change Lock Method") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Verify current ${currentMethod.label}",
          style = MaterialTheme.typography.titleSmall,
        )
        when (currentMethod) {
          PrimaryAuthMethod.PIN -> {
            SecretCredentialTextField(
              value = currentSecret,
              onValueChange = {
                currentSecret = it.filter { ch -> ch.isDigit() }
                localError = null
              },
              label = "Current PIN",
              keyboardType = KeyboardType.NumberPassword,
              inputTestTag = "change_current_pin",
              toggleTestTag = "change_current_pin_visibility_toggle",
              enabled = !isBusy,
              showContentDescription = "Show current PIN",
              hideContentDescription = "Hide current PIN",
            )
          }
          PrimaryAuthMethod.PASSWORD -> {
            SecretCredentialTextField(
              value = currentSecret,
              onValueChange = {
                currentSecret = it
                localError = null
              },
              label = "Current password",
              keyboardType = KeyboardType.Password,
              inputTestTag = "change_current_password",
              toggleTestTag = "change_current_password_visibility_toggle",
              enabled = !isBusy,
              showContentDescription = "Show current password",
              hideContentDescription = "Hide current password",
            )
          }
          PrimaryAuthMethod.PATTERN -> {
            PatternLockPad(
              selectedNodes = currentPattern,
              onNodesChanged = {
                currentPattern = it
                if (it.isNotEmpty()) localError = null
              },
              onPatternCompleted = { completed ->
                val raw = completed.joinToString("-")
                val err = CredentialValidator.validate(PrimaryAuthMethod.PATTERN, raw)
                if (err != null) {
                  localError = err
                  currentPattern = emptyList()
                  currentPatternResetNonce++
                } else {
                  currentPattern = completed
                  localError = null
                }
              },
              onPatternCancelled = {
                currentPattern = emptyList()
                currentPatternResetNonce++
              },
              enabled = !isBusy,
              resetTrigger = currentPatternResetNonce,
              tagPrefix = "change_current_pattern",
            )
          }
        }

        Text(text = "New lock method", style = MaterialTheme.typography.titleSmall)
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
                confirmNewSecret = ""
                newPatternStage = PatternSetupStage.CREATE
                newPattern = emptyList()
                confirmNewPattern = emptyList()
                newPatternResetNonce++
                localError = null
              },
              label = { Text(method.label) },
              modifier = Modifier.testTag("change_new_method_${method.name.lowercase()}"),
            )
          }
        }

        val displayError = localError ?: errorMessage
        if (!displayError.isNullOrBlank()) {
          Text(
            text = displayError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("change_error_text"),
          )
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
              inputTestTag = "change_new_pin",
              toggleTestTag = "change_new_pin_visibility_toggle",
              enabled = !isBusy,
              resetVisibilityKey = newMethod,
              showContentDescription = "Show new PIN",
              hideContentDescription = "Hide new PIN",
            )
            SecretCredentialTextField(
              value = confirmNewSecret,
              onValueChange = {
                confirmNewSecret = it.filter { ch -> ch.isDigit() }
                localError = null
              },
              label = "Confirm new PIN",
              keyboardType = KeyboardType.NumberPassword,
              inputTestTag = "change_confirm_pin",
              toggleTestTag = "change_confirm_pin_visibility_toggle",
              enabled = !isBusy,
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
              inputTestTag = "change_new_password",
              toggleTestTag = "change_new_password_visibility_toggle",
              enabled = !isBusy,
              resetVisibilityKey = newMethod,
              showContentDescription = "Show new password",
              hideContentDescription = "Hide new password",
            )
            SecretCredentialTextField(
              value = confirmNewSecret,
              onValueChange = {
                confirmNewSecret = it
                localError = null
              },
              label = "Confirm new password",
              keyboardType = KeyboardType.Password,
              inputTestTag = "change_confirm_password",
              toggleTestTag = "change_confirm_password_visibility_toggle",
              enabled = !isBusy,
              resetVisibilityKey = newMethod,
              showContentDescription = "Show confirm password",
              hideContentDescription = "Hide confirm password",
            )
          }
          PrimaryAuthMethod.PATTERN -> {
            when (newPatternStage) {
              PatternSetupStage.CREATE -> {
                key("change_pattern_create") {
                  Text(
                    text = "Step 1 of 2 • Create New Pattern",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("change_pattern_stage_title"),
                  )
                  PatternLockPad(
                    selectedNodes = newPattern,
                    onNodesChanged = {
                      newPattern = it
                      if (it.isNotEmpty()) localError = null
                    },
                    onPatternCompleted = { completed ->
                      val raw = completed.joinToString("-")
                      val err = CredentialValidator.validate(PrimaryAuthMethod.PATTERN, raw)
                      if (err != null) {
                        localError = err
                        newPattern = emptyList()
                        newPatternResetNonce++
                      } else {
                        newPattern = completed
                        confirmNewPattern = emptyList()
                        newPatternResetNonce++
                        localError = null
                        newPatternStage = PatternSetupStage.CONFIRM
                      }
                    },
                    onPatternCancelled = {
                      newPattern = emptyList()
                      newPatternResetNonce++
                    },
                    enabled = !isBusy,
                    resetTrigger = newPatternResetNonce,
                    tagPrefix = "change_new_pattern",
                  )
                }
              }

              PatternSetupStage.CONFIRM -> {
                key("change_pattern_confirm") {
                  Text(
                    text = "Step 2 of 2 • Confirm New Pattern",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("change_pattern_stage_title"),
                  )
                  PatternLockPad(
                    selectedNodes = confirmNewPattern,
                    onNodesChanged = {
                      confirmNewPattern = it
                      if (it.isNotEmpty()) localError = null
                    },
                    onPatternCompleted = { completed ->
                      if (completed != newPattern) {
                        localError = "New pattern entries do not match. Try again."
                        confirmNewPattern = emptyList()
                        newPatternResetNonce++
                      } else {
                        val firstNew = newPattern.joinToString("-")
                        val curRaw =
                          if (currentMethod == PrimaryAuthMethod.PATTERN) {
                            currentPattern.joinToString("-")
                          } else {
                            currentSecret
                          }
                        val hasCurrent =
                          if (currentMethod == PrimaryAuthMethod.PATTERN) currentPattern.size >= 4
                          else currentSecret.isNotEmpty()
                        if (hasCurrent) {
                          localError = null
                          onConfirm(curRaw, PrimaryAuthMethod.PATTERN, firstNew)
                        } else {
                          confirmNewPattern = completed
                          localError =
                            "Verify your current ${currentMethod.label} above, then tap Update."
                        }
                      }
                    },
                    onPatternCancelled = {
                      confirmNewPattern = emptyList()
                      newPatternResetNonce++
                    },
                    enabled = !isBusy,
                    resetTrigger = newPatternResetNonce,
                    tagPrefix = "change_confirm_pattern",
                  )
                  OutlinedButton(
                    onClick = {
                      newPattern = emptyList()
                      confirmNewPattern = emptyList()
                      newPatternResetNonce++
                      localError = null
                      newPatternStage = PatternSetupStage.CREATE
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("change_pattern_restart_button"),
                  ) {
                    Text("Create Different Pattern")
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val curRaw =
            if (currentMethod == PrimaryAuthMethod.PATTERN) currentPattern.joinToString("-")
            else currentSecret
          val firstNew =
            if (newMethod == PrimaryAuthMethod.PATTERN) newPattern.joinToString("-") else newSecret
          val secondNew =
            if (newMethod == PrimaryAuthMethod.PATTERN) confirmNewPattern.joinToString("-")
            else confirmNewSecret

          val err = CredentialValidator.validate(newMethod, firstNew)
          if (err != null) {
            localError = err
            return@Button
          }
          if (firstNew != secondNew) {
            localError = "New credentials do not match."
            return@Button
          }
          onConfirm(curRaw, newMethod, firstNew)
        },
        enabled = !isBusy,
        modifier = Modifier.testTag("change_auth_confirm_button"),
      ) {
        Text("Update")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
    },
  )
}

@Composable
fun ProtectionManageDialog(
  scopeLabel: String,
  status: ItemSecurityStatus,
  biometricCapability: BiometricCapability,
  deviceCredentialCapability: DeviceCredentialCapability = DeviceCredentialCapability(false, ""),
  onLockNow: () -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onToggleDeviceCredential: (Boolean) -> Unit = {},
  onRegenerateRecoveryCode: (String) -> Unit = {},
  onChangeAuthMethod: () -> Unit,
  onRemoveProtection: () -> Unit,
  onDismiss: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  var pendingNewRecoveryCode by remember { mutableStateOf<String?>(null) }
  var savedNewCodeConfirmed by remember { mutableStateOf(false) }
  var copiedFeedback by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("$scopeLabel Security") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        val stagedCode = pendingNewRecoveryCode
        if (stagedCode != null) {
          Text(
            text =
              "Save this new recovery code. Saving replaces any previous recovery code for this $scopeLabel.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = stagedCode,
                style =
                  MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("manage_recovery_code_display"),
              )
              OutlinedButton(
                onClick = {
                  clipboardManager.setText(AnnotatedString(stagedCode))
                  copiedFeedback = true
                },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (copiedFeedback) "Copied to Clipboard" else "Copy Recovery Code")
              }
            }
          }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { savedNewCodeConfirmed = !savedNewCodeConfirmed },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = savedNewCodeConfirmed,
              onCheckedChange = { savedNewCodeConfirmed = it },
              modifier = Modifier.testTag("manage_recovery_saved_checkbox"),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("I have saved this recovery code", style = MaterialTheme.typography.bodySmall)
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                pendingNewRecoveryCode = null
                savedNewCodeConfirmed = false
                copiedFeedback = false
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("Back")
            }
            Button(
              onClick = {
                onRegenerateRecoveryCode(stagedCode)
                pendingNewRecoveryCode = null
                savedNewCodeConfirmed = false
                copiedFeedback = false
              },
              enabled = savedNewCodeConfirmed,
              modifier = Modifier.weight(1f).testTag("manage_recovery_save_button"),
            ) {
              Text("Save Code")
            }
          }
        } else {
          Text(
            text =
              "Protected with ${status.authMethod?.label ?: "Credential"} (AES-256-GCM + Argon2id).",
            style = MaterialTheme.typography.bodyMedium,
          )
          if (biometricCapability.canAuthenticateStrong || status.biometricEnabled) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Fingerprint unlock",
                style = MaterialTheme.typography.bodyMedium,
              )
              Switch(
                checked = status.biometricEnabled,
                onCheckedChange = onToggleBiometric,
                modifier = Modifier.testTag("manage_biometric_switch"),
              )
            }
          }
          if (deviceCredentialCapability.isDeviceSecure || status.deviceCredentialEnabled) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Device screen lock recovery",
                style = MaterialTheme.typography.bodyMedium,
              )
              Switch(
                checked = status.deviceCredentialEnabled,
                onCheckedChange = onToggleDeviceCredential,
                modifier = Modifier.testTag("manage_device_credential_switch"),
              )
            }
          }
          OutlinedButton(
            onClick = {
              pendingNewRecoveryCode = OfflineRecoveryCode.generate()
              savedNewCodeConfirmed = false
              copiedFeedback = false
            },
            modifier = Modifier.fillMaxWidth().testTag("manage_recovery_code_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              if (status.recoveryCodeEnabled) "Regenerate Recovery Code"
              else "Set Up Offline Recovery Code"
            )
          }
          OutlinedButton(
            onClick = onLockNow,
            modifier = Modifier.fillMaxWidth().testTag("manage_lock_now_button"),
          ) {
            Text("Lock $scopeLabel Now")
          }
          OutlinedButton(
            onClick = onChangeAuthMethod,
            modifier = Modifier.fillMaxWidth().testTag("manage_change_auth_button"),
          ) {
            Text("Change Lock Method")
          }
          TextButton(
            onClick = onRemoveProtection,
            modifier = Modifier.fillMaxWidth().testTag("manage_remove_protection_button"),
          ) {
            Text("Remove Protection", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )
}

@Composable
fun SecurityUnlockGate(
  scope: ProtectedScope,
  status: ItemSecurityStatus,
  biometricAvailableOnDevice: Boolean,
  isBusy: Boolean,
  errorMessage: String?,
  onSubmitCredential: (String) -> Unit,
  onRequestBiometricUnlock: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  onForgotCredential: (() -> Unit)? = null,
) {
  val authMethod = status.authMethod ?: PrimaryAuthMethod.PIN
  var secretInput by remember(authMethod) { mutableStateOf("") }
  var patternNodes by remember(authMethod) { mutableStateOf<List<Int>>(emptyList()) }
  var patternResetNonce by remember(authMethod) { mutableIntStateOf(0) }
  var localPatternError by remember(authMethod) { mutableStateOf<String?>(null) }
  var remainingMs by remember(status.lockoutRemainingMs) {
    mutableStateOf(status.lockoutRemainingMs)
  }

  LaunchedEffect(errorMessage, isBusy) {
    if (!isBusy && !errorMessage.isNullOrBlank() && authMethod == PrimaryAuthMethod.PATTERN) {
      patternNodes = emptyList()
      patternResetNonce++
    }
  }

  LaunchedEffect(status.lockoutRemainingMs) {
    remainingMs = status.lockoutRemainingMs
    while (remainingMs > 0L) {
      delay(1_000L)
      remainingMs = (remainingMs - 1_000L).coerceAtLeast(0L)
    }
  }

  val isLockedOut = remainingMs > 0L
  val titleLabel =
    if (scope == ProtectedScope.NOTE) "Protected Note" else "Protected Journal"

  Box(
    modifier = modifier.fillMaxSize().padding(16.dp).testTag("security_unlock_gate"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
    ) {
      Column(
        modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          modifier = Modifier.size(30.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = titleLabel,
          style = MaterialTheme.typography.headlineSmall,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "Authenticate with your ${authMethod.label} to view or edit.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        if (isLockedOut) {
          val seconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
          Text(
            text = "Too many failed attempts. Try again in ${seconds}s.",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("unlock_lockout_message"),
          )
        }

        when (authMethod) {
          PrimaryAuthMethod.PIN -> {
            SecretCredentialTextField(
              value = secretInput,
              onValueChange = { secretInput = it.filter { ch -> ch.isDigit() } },
              label = "Enter PIN",
              keyboardType = KeyboardType.NumberPassword,
              inputTestTag = "unlock_pin_input",
              toggleTestTag = "unlock_pin_visibility_toggle",
              enabled = !isBusy && !isLockedOut,
              resetVisibilityKey = authMethod,
              showContentDescription = "Show PIN",
              hideContentDescription = "Hide PIN",
            )
          }
          PrimaryAuthMethod.PASSWORD -> {
            SecretCredentialTextField(
              value = secretInput,
              onValueChange = { secretInput = it },
              label = "Enter password",
              keyboardType = KeyboardType.Password,
              inputTestTag = "unlock_password_input",
              toggleTestTag = "unlock_password_visibility_toggle",
              enabled = !isBusy && !isLockedOut,
              resetVisibilityKey = authMethod,
              showContentDescription = "Show password",
              hideContentDescription = "Hide password",
            )
          }
          PrimaryAuthMethod.PATTERN -> {
            PatternLockPad(
              selectedNodes = patternNodes,
              onNodesChanged = { nodes ->
                patternNodes = nodes
                if (nodes.isNotEmpty()) localPatternError = null
              },
              onPatternCompleted = { completed ->
                val raw = completed.joinToString("-")
                val err = CredentialValidator.validate(PrimaryAuthMethod.PATTERN, raw)
                if (err != null) {
                  localPatternError = err
                  patternNodes = emptyList()
                  patternResetNonce++
                } else {
                  localPatternError = null
                  patternNodes = completed
                  onSubmitCredential(raw)
                }
              },
              onPatternCancelled = {
                patternNodes = emptyList()
                patternResetNonce++
              },
              enabled = !isBusy && !isLockedOut,
              resetTrigger = patternResetNonce,
              tagPrefix = "unlock_pattern",
            )
          }
        }

        val combinedError = localPatternError ?: errorMessage
        if (!combinedError.isNullOrBlank()) {
          Text(
            text = combinedError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("unlock_error_message"),
          )
        }

        Button(
          onClick = {
            val raw =
              if (authMethod == PrimaryAuthMethod.PATTERN) patternNodes.joinToString("-")
              else secretInput
            onSubmitCredential(raw)
          },
          enabled =
            !isBusy &&
              !isLockedOut &&
              (if (authMethod == PrimaryAuthMethod.PATTERN) patternNodes.size >= 4
              else secretInput.isNotEmpty()),
          modifier = Modifier.fillMaxWidth().testTag("unlock_submit_button"),
        ) {
          if (isBusy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          } else {
            Text("Unlock")
          }
        }

        if (status.biometricEnabled && biometricAvailableOnDevice) {
          OutlinedButton(
            onClick = onRequestBiometricUnlock,
            enabled = !isBusy && !isLockedOut,
            modifier = Modifier.fillMaxWidth().testTag("unlock_biometric_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Fingerprint,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Unlock with Fingerprint")
          }
        }

        if (onForgotCredential != null) {
          TextButton(
            onClick = onForgotCredential,
            enabled = !isBusy,
            modifier = Modifier.testTag("unlock_forgot_button"),
          ) {
            Text("Forgot ${authMethod.label}?")
          }
        }

        TextButton(
          onClick = onNavigateBack,
          modifier = Modifier.testTag("unlock_back_button"),
        ) {
          Text("Back")
        }
      }
    }
  }
}
