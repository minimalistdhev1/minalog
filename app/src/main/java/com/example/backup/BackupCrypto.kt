package com.example.backup

import com.example.security.CryptoEngine
import com.example.security.KdfParams
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class BackupCryptoException(message: String, cause: Throwable? = null) :
  Exception(message, cause)

object BackupCrypto {

  private const val AES_ALGORITHM = "AES"
  private const val AES_GCM = "AES/GCM/NoPadding"
  private const val GCM_IV_BYTES = 12
  private const val GCM_TAG_BITS = 128
  private const val SALT_BYTES = 16
  private const val KDF_ID_ARGON2ID = 1
  private const val HEADER_BYTE_LENGTH = 4 + 4 + 1 + 4 + 4 + 4 + SALT_BYTES + 4 // 41 bytes
  private val secureRandom = SecureRandom()

  fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { b -> "%02x".format(b) }
  }

  fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
      val buffer = ByteArray(16 * 1024)
      while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { b -> "%02x".format(b) }
  }

  fun sanitizeZipEntryPath(baseDir: File, entryName: String): File {
    require(entryName.isNotBlank()) { "Archive contains an empty entry path." }
    require(!entryName.startsWith("/") && !entryName.startsWith("\\")) {
      "Archive contains an unsafe absolute path."
    }
    require(!entryName.contains('\u0000')) { "Archive contains an invalid path." }
    val normalized = entryName.replace('\\', '/')
    val segments = normalized.split('/')
    require(segments.none { it == ".." || it == "." }) {
      "Archive contains a disallowed relative path segment."
    }
    val baseCanonical = baseDir.canonicalFile
    val targetFile = File(baseCanonical, normalized).canonicalFile
    val basePrefix = baseCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
    require(targetFile.path.startsWith(basePrefix)) {
      "Archive entry escapes destination directory."
    }
    return targetFile
  }

  fun encryptStream(
    passwordChars: CharArray,
    plaintextZipInput: InputStream,
    encryptedOutput: OutputStream,
    kdfParams: KdfParams = KdfParams(),
    chunkSize: Int = BackupConstants.CHUNK_SIZE_BYTES,
    isCancelled: () -> Boolean = { false },
  ) {
    require(passwordChars.size >= BackupConstants.MIN_BACKUP_PASSWORD_LENGTH) {
      "Backup password must be at least ${BackupConstants.MIN_BACKUP_PASSWORD_LENGTH} characters."
    }
    val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
    val headerBytes = buildHeaderBytes(BackupConstants.BACKUP_FORMAT_VERSION, kdfParams, salt, chunkSize)
    val key = deriveBackupKey(passwordChars, salt, kdfParams)
    val keySpec = SecretKeySpec(key, AES_ALGORITHM)
    val bufferedIn = BufferedInputStream(plaintextZipInput, chunkSize)
    val dataOut = DataOutputStream(BufferedOutputStream(encryptedOutput, chunkSize + 64))

    try {
      dataOut.write(headerBytes)

      val readBuf = ByteArray(chunkSize)
      var currentCount = readFullyUpTo(bufferedIn, readBuf)
      var chunkIndex = 0L

      while (true) {
        if (isCancelled()) throw java.util.concurrent.CancellationException("Backup cancelled")
        val nextBuf = ByteArray(chunkSize)
        val nextCount =
          if (currentCount < chunkSize) 0 else readFullyUpTo(bufferedIn, nextBuf)
        val isFinal = nextCount <= 0

        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildChunkAad(headerBytes, chunkIndex, isFinal))
        val plainSlice =
          if (currentCount == readBuf.size) readBuf else readBuf.copyOf(currentCount)
        val encrypted = cipher.doFinal(plainSlice)
        plainSlice.fill(0)

        dataOut.writeInt(encrypted.size)
        dataOut.write(iv)
        dataOut.write(encrypted)

        if (isFinal) {
          nextBuf.fill(0)
          break
        }
        System.arraycopy(nextBuf, 0, readBuf, 0, nextCount)
        nextBuf.fill(0)
        currentCount = nextCount
        chunkIndex++
      }
      readBuf.fill(0)
      dataOut.flush()
    } finally {
      key.fill(0)
    }
  }

  fun readHeader(input: InputStream): BackupEnvelopeHeader {
    val raw = ByteArray(HEADER_BYTE_LENGTH)
    val dataIn = DataInputStream(input)
    try {
      dataIn.readFully(raw)
    } catch (_: EOFException) {
      throw BackupCryptoException("This file is not a valid Minalog backup archive.")
    }

    val buf = ByteBuffer.wrap(raw)
    val magicBytes = ByteArray(4)
    buf.get(magicBytes)
    val magic = String(magicBytes, StandardCharsets.US_ASCII)
    if (magic != BackupConstants.BACKUP_MAGIC) {
      throw BackupCryptoException("Selected file is not a supported Minalog backup (.mmbackup).")
    }

    val version = buf.int
    if (version != BackupConstants.BACKUP_FORMAT_VERSION) {
      throw BackupCryptoException("Unsupported backup format version ($version).")
    }

    val kdfId = buf.get().toInt() and 0xFF
    if (kdfId != KDF_ID_ARGON2ID) {
      throw BackupCryptoException("Unsupported backup key derivation algorithm ($kdfId).")
    }

    val memoryKiB = buf.int
    val iterations = buf.int
    val parallelism = buf.int
    if (
      memoryKiB !in 1_024..262_144 ||
        iterations !in 1..20 ||
        parallelism !in 1..8
    ) {
      throw BackupCryptoException("Backup header contains invalid encryption parameters.")
    }

    val salt = ByteArray(SALT_BYTES)
    buf.get(salt)
    val chunkSize = buf.int
    if (chunkSize !in 4_096..1_048_576) {
      throw BackupCryptoException("Backup header contains an invalid chunk size.")
    }

    return BackupEnvelopeHeader(
      formatVersion = version,
      kdfParams =
        KdfParams(
          algorithm = "ARGON2ID_V1",
          memoryKiB = memoryKiB,
          iterations = iterations,
          parallelism = parallelism,
        ),
      salt = salt,
      chunkSize = chunkSize,
      rawHeaderBytes = raw,
    )
  }

  fun decryptStream(
    passwordChars: CharArray,
    encryptedInput: InputStream,
    plaintextZipOutput: OutputStream,
    isCancelled: () -> Boolean = { false },
  ): BackupEnvelopeHeader {
    val bufferedIn = BufferedInputStream(encryptedInput, BackupConstants.CHUNK_SIZE_BYTES + 64)
    val header = readHeader(bufferedIn)
    val key = deriveBackupKey(passwordChars, header.salt, header.kdfParams)
    val keySpec = SecretKeySpec(key, AES_ALGORITHM)
    val dataIn = DataInputStream(bufferedIn)
    val bufferedOut = BufferedOutputStream(plaintextZipOutput, header.chunkSize)

    try {
      var chunkIndex = 0L
      var sawFinalChunk = false

      while (true) {
        if (isCancelled()) throw java.util.concurrent.CancellationException("Restore cancelled")
        val cipherLen: Int =
          try {
            dataIn.readInt()
          } catch (_: EOFException) {
            if (!sawFinalChunk) {
              throw BackupCryptoException("Backup file is incomplete or truncated.")
            }
            break
          }

        if (sawFinalChunk) {
          throw BackupCryptoException("Backup file contains unexpected trailing data.")
        }
        val maxFrameBytes = header.chunkSize + 64
        if (cipherLen < 16 || cipherLen > maxFrameBytes) {
          throw BackupCryptoException("Backup file is corrupted or malformed.")
        }

        val iv = ByteArray(GCM_IV_BYTES)
        val ciphertext = ByteArray(cipherLen)
        try {
          dataIn.readFully(iv)
          dataIn.readFully(ciphertext)
        } catch (_: EOFException) {
          throw BackupCryptoException("Backup file is incomplete or truncated.")
        }

        val isAtEof = bufferedIn.peekNextByteOrMinusOne() == -1
        val plain =
          try {
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildChunkAad(header.rawHeaderBytes, chunkIndex, isAtEof))
            cipher.doFinal(ciphertext)
          } catch (badTag: AEADBadTagException) {
            throw BackupCryptoException(
              "Incorrect backup password or the backup file has been modified.",
              badTag,
            )
          }

        bufferedOut.write(plain)
        plain.fill(0)

        if (isAtEof) {
          sawFinalChunk = true
        }
        chunkIndex++
      }

      if (!sawFinalChunk) {
        throw BackupCryptoException("Backup archive contains no data.")
      }
      bufferedOut.flush()
      return header
    } finally {
      key.fill(0)
    }
  }

  private fun BufferedInputStream.peekNextByteOrMinusOne(): Int {
    mark(1)
    val b = read()
    reset()
    return b
  }

  private fun readFullyUpTo(input: InputStream, target: ByteArray): Int {
    var total = 0
    while (total < target.size) {
      val read = input.read(target, total, target.size - total)
      if (read <= 0) break
      total += read
    }
    return total
  }

  private fun deriveBackupKey(
    passwordChars: CharArray,
    salt: ByteArray,
    params: KdfParams,
  ): ByteArray {
    val utf8Bytes = charArrayToUtf8Bytes(passwordChars)
    val domainSalt =
      MessageDigest.getInstance("SHA-256")
        .digest("mandms-backup-kdf-v1:".toByteArray(StandardCharsets.UTF_8) + salt)
        .copyOf(16)
    val output = ByteArray(params.hashLengthBytes)
    try {
      val argon2Params =
        org.bouncycastle.crypto.params.Argon2Parameters.Builder(
          org.bouncycastle.crypto.params.Argon2Parameters.ARGON2_id
        )
          .withVersion(org.bouncycastle.crypto.params.Argon2Parameters.ARGON2_VERSION_13)
          .withSalt(domainSalt)
          .withMemoryAsKB(params.memoryKiB)
          .withIterations(params.iterations)
          .withParallelism(params.parallelism)
          .build()
      val generator = org.bouncycastle.crypto.generators.Argon2BytesGenerator()
      generator.init(argon2Params)
      generator.generateBytes(utf8Bytes, output)
      return output
    } finally {
      utf8Bytes.fill(0)
    }
  }

  private fun charArrayToUtf8Bytes(chars: CharArray): ByteArray {
    val byteBuffer = StandardCharsets.UTF_8.encode(CharBuffer.wrap(chars))
    val out = ByteArray(byteBuffer.remaining())
    byteBuffer.get(out)
    if (byteBuffer.hasArray()) {
      byteBuffer.array().fill(0)
    }
    return out
  }

  private fun buildHeaderBytes(
    version: Int,
    kdfParams: KdfParams,
    salt: ByteArray,
    chunkSize: Int,
  ): ByteArray {
    val out = ByteArrayOutputStream(HEADER_BYTE_LENGTH)
    DataOutputStream(out).use { dos ->
      dos.write(BackupConstants.BACKUP_MAGIC.toByteArray(StandardCharsets.US_ASCII))
      dos.writeInt(version)
      dos.writeByte(KDF_ID_ARGON2ID)
      dos.writeInt(kdfParams.memoryKiB)
      dos.writeInt(kdfParams.iterations)
      dos.writeInt(kdfParams.parallelism)
      dos.write(salt)
      dos.writeInt(chunkSize)
    }
    return out.toByteArray()
  }

  private fun buildChunkAad(headerBytes: ByteArray, chunkIndex: Long, isFinal: Boolean): ByteArray {
    return ByteBuffer.allocate(headerBytes.size + 8 + 1)
      .put(headerBytes)
      .putLong(chunkIndex)
      .put(if (isFinal) 1.toByte() else 0.toByte())
      .array()
  }
}
