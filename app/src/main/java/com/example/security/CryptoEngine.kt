package com.example.security

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

object CryptoEngine {

  private const val AES_ALGORITHM = "AES"
  private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
  private const val GCM_IV_LENGTH_BYTES = 12
  private const val GCM_TAG_LENGTH_BITS = 128
  private const val DEK_LENGTH_BYTES = 32
  private const val SALT_LENGTH_BYTES = 16
  const val CURRENT_ENCRYPTION_VERSION = 1

  private val secureRandom = SecureRandom()

  fun generateDek(): ByteArray = ByteArray(DEK_LENGTH_BYTES).also { secureRandom.nextBytes(it) }

  fun generateSalt(): ByteArray = ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }

  fun deriveKekArgon2id(
    normalizedCredential: String,
    salt: ByteArray,
    params: KdfParams = KdfParams(),
  ): ByteArray {
    val passwordBytes = normalizedCredential.toByteArray(StandardCharsets.UTF_8)
    val output = ByteArray(params.hashLengthBytes)
    try {
      val argon2Params =
        Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
          .withVersion(Argon2Parameters.ARGON2_VERSION_13)
          .withSalt(salt)
          .withMemoryAsKB(params.memoryKiB)
          .withIterations(params.iterations)
          .withParallelism(params.parallelism)
          .build()
      val generator = Argon2BytesGenerator()
      generator.init(argon2Params)
      generator.generateBytes(passwordBytes, output)
      return output
    } finally {
      passwordBytes.fill(0)
    }
  }

  fun buildAad(
    scope: ProtectedScope,
    targetId: Long,
    fieldName: String,
    version: Int = CURRENT_ENCRYPTION_VERSION,
  ): ByteArray = "mandms:v$version:${scope.name}:$targetId:$fieldName".toByteArray(StandardCharsets.UTF_8)

  fun encryptString(
    keyBytes: ByteArray,
    plaintext: String,
    aad: ByteArray,
  ): String {
    val plainBytes = plaintext.toByteArray(StandardCharsets.UTF_8)
    try {
      val encrypted = encryptBytes(keyBytes, plainBytes, aad)
      return Base64.encodeToString(encrypted, Base64.NO_WRAP)
    } finally {
      plainBytes.fill(0)
    }
  }

  fun decryptString(
    keyBytes: ByteArray,
    encodedPayload: String,
    aad: ByteArray,
  ): String {
    val packed = Base64.decode(encodedPayload, Base64.NO_WRAP)
    val plainBytes = decryptBytes(keyBytes, packed, aad)
    return try {
      String(plainBytes, StandardCharsets.UTF_8)
    } finally {
      plainBytes.fill(0)
    }
  }

  fun encryptBytes(
    keyBytes: ByteArray,
    plaintext: ByteArray,
    aad: ByteArray,
  ): ByteArray {
    val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    val keySpec = SecretKeySpec(keyBytes, AES_ALGORITHM)
    cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
    cipher.updateAAD(aad)
    val ciphertext = cipher.doFinal(plaintext)
    return ByteArray(iv.size + ciphertext.size).apply {
      System.arraycopy(iv, 0, this, 0, iv.size)
      System.arraycopy(ciphertext, 0, this, iv.size, ciphertext.size)
    }
  }

  fun decryptBytes(
    keyBytes: ByteArray,
    packedIvAndCiphertext: ByteArray,
    aad: ByteArray,
  ): ByteArray {
    require(packedIvAndCiphertext.size > GCM_IV_LENGTH_BYTES) {
      "Malformed encrypted payload."
    }
    val iv = packedIvAndCiphertext.copyOfRange(0, GCM_IV_LENGTH_BYTES)
    val ciphertext =
      packedIvAndCiphertext.copyOfRange(GCM_IV_LENGTH_BYTES, packedIvAndCiphertext.size)
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    val keySpec = SecretKeySpec(keyBytes, AES_ALGORITHM)
    cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
    cipher.updateAAD(aad)
    return cipher.doFinal(ciphertext)
  }

  fun packIvAndCiphertext(iv: ByteArray, ciphertext: ByteArray): String {
    require(iv.size == GCM_IV_LENGTH_BYTES) { "Invalid IV length." }
    val packed = ByteArray(iv.size + ciphertext.size)
    System.arraycopy(iv, 0, packed, 0, iv.size)
    System.arraycopy(ciphertext, 0, packed, iv.size, ciphertext.size)
    return Base64.encodeToString(packed, Base64.NO_WRAP)
  }

  fun unpackIvAndCiphertext(encoded: String): Pair<ByteArray, ByteArray> {
    val packed = Base64.decode(encoded, Base64.NO_WRAP)
    require(packed.size > GCM_IV_LENGTH_BYTES) { "Malformed biometric encrypted payload." }
    val iv = packed.copyOfRange(0, GCM_IV_LENGTH_BYTES)
    val ciphertext = packed.copyOfRange(GCM_IV_LENGTH_BYTES, packed.size)
    return iv to ciphertext
  }
}
