package com.example.audio

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.UUID

class InsufficientStorageException(message: String) : Exception(message)

object AudioStorageHelper {

  const val AUDIO_DIR_NAME = "audio"
  const val MIN_REQUIRED_BYTES = 2L * 1024L * 1024L

  fun audioDirectory(context: Context): File {
    return File(context.filesDir, AUDIO_DIR_NAME).apply {
      if (!exists()) {
        mkdirs()
      }
    }
  }

  fun availableBytes(context: Context): Long {
    val dir = audioDirectory(context)
    return runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(0L)
  }

  fun hasSufficientStorage(
    context: Context,
    minBytes: Long = MIN_REQUIRED_BYTES,
  ): Boolean = availableBytes(context) >= minBytes

  fun createTempRecordingFile(context: Context): File {
    val dir = audioDirectory(context)
    return File(dir, "tmp_rec_${UUID.randomUUID()}.m4a")
  }

  fun createPlainAudioFile(context: Context, attachmentId: Long): File {
    val dir = audioDirectory(context)
    return File(dir, "aud_${attachmentId}_${System.currentTimeMillis()}.m4a")
  }

  fun createEncryptedAudioFile(context: Context, attachmentId: Long): File {
    val dir = audioDirectory(context)
    return File(dir, "enc_${attachmentId}_${System.currentTimeMillis()}.enc")
  }

  fun secureDeleteFile(path: String?) {
    if (path.isNullOrBlank()) return
    secureDeleteFile(File(path))
  }

  fun secureDeleteFile(file: File?) {
    if (file == null || !file.exists()) return
    runCatching {
      val len = file.length()
      if (len > 0L && file.isFile) {
        RandomAccessFile(file, "rw").use { raf ->
          val buffer = ByteArray(8192)
          var remaining = len
          while (remaining > 0L) {
            val chunk = minOf(remaining, buffer.size.toLong()).toInt()
            raf.write(buffer, 0, chunk)
            remaining -= chunk
          }
          raf.fd.sync()
        }
      }
    }
    runCatching { file.delete() }
  }

  fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
  }
}
