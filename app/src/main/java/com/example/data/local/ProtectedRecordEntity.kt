package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "protected_records")
data class ProtectedRecordEntity(
  @PrimaryKey val recordKey: String,
  val scope: String,
  val targetId: Long,
  val authMethod: String,
  val kdfAlgorithm: String,
  val kdfSaltBase64: String,
  val kdfIterations: Int,
  val kdfMemoryKiB: Int,
  val kdfParallelism: Int,
  val credentialWrappedDekBase64: String,
  val biometricEnabled: Boolean = false,
  val biometricWrappedDekBase64: String? = null,
  val biometricKeyAlias: String? = null,
  val hardwareBackedReported: Boolean = false,
  val failedAttempts: Int = 0,
  val lockoutUntilEpochMs: Long = 0L,
  val recoveryEnabled: Boolean = false,
  val recoverySaltBase64: String? = null,
  val recoveryKdfAlgorithm: String? = null,
  val recoveryKdfIterations: Int = 0,
  val recoveryKdfMemoryKiB: Int = 0,
  val recoveryKdfParallelism: Int = 0,
  val recoveryWrappedDekBase64: String? = null,
  val recoveryFailedAttempts: Int = 0,
  val recoveryLockoutUntilEpochMs: Long = 0L,
  val deviceCredentialEnabled: Boolean = false,
  val deviceCredentialWrappedDekBase64: String? = null,
  val deviceCredentialKeyAlias: String? = null,
  val updatedAt: Long = System.currentTimeMillis(),
)
