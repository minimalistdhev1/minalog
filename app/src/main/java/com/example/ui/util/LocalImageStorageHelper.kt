package com.example.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LocalImageStorageHelper {

  private const val LEGACY_WALLPAPER_FILENAME = "mandms_transparent_wallpaper.jpg"
  private const val WALLPAPERS_DIR = "wallpapers"
  private const val JOURNAL_COVERS_DIR = "journal_covers"
  private const val NOTE_WALLPAPERS_DIR = "note_wallpapers"
  const val ASSET_URI_PREFIX = "asset://"
  private const val CURATED_COVERS_PREFIX = "curated_covers/"
  private const val ASSET_CACHE_DIR = "curated_asset_cache"
  private const val STAGING_DIR = "img_import_staging"
  const val MAX_IMAGE_DIM_PX = 2048
  const val THUMBNAIL_MAX_DIM_PX = 512
  const val PREVIEW_MAX_DIM_PX = 1200
  private const val MAX_IMPORT_BYTES = 64L * 1024L * 1024L

  fun isAssetPath(path: String?): Boolean = path?.startsWith(ASSET_URI_PREFIX) == true

  fun resolveAssetRelativePath(path: String?): String? {
    if (path.isNullOrBlank() || !path.startsWith(ASSET_URI_PREFIX)) return null
    val rel = path.removePrefix(ASSET_URI_PREFIX).trimStart('/')
    if (rel.isBlank() || rel.contains("..") || !rel.startsWith(CURATED_COVERS_PREFIX)) return null
    return rel
  }

  private val bitmapCache =
    object : LruCache<String, CachedBitmapEntry>(24 * 1024 * 1024) {
      override fun sizeOf(key: String, value: CachedBitmapEntry): Int = value.byteCount
    }

  private data class CachedBitmapEntry(
    val path: String,
    val imageBitmap: ImageBitmap,
    val byteCount: Int,
  )

  suspend fun saveWallpaperFromUri(context: Context, uri: Uri): Result<String> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val dir = File(appContext.filesDir, WALLPAPERS_DIR).apply { mkdirs() }
      importAndSaveImage(
        context = appContext,
        uri = uri,
        destDir = dir,
        baseName = "mandms_transparent_wallpaper_${System.currentTimeMillis()}_${System.nanoTime()}",
      )
    }

  suspend fun saveWallpaperFromAsset(context: Context, assetUri: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val relPath =
          resolveAssetRelativePath(assetUri) ?: error("Invalid curated cover path.")
        val appContext = context.applicationContext
        val dir = File(appContext.filesDir, WALLPAPERS_DIR).apply { mkdirs() }
        val ext = relPath.substringAfterLast('.', "jpg").ifBlank { "jpg" }
        val destFile =
          File(
            dir,
            "mandms_transparent_wallpaper_${System.currentTimeMillis()}_${System.nanoTime()}.$ext",
          )
        appContext.assets.open(relPath).use { input ->
          FileOutputStream(destFile).use { output -> input.copyTo(output) }
        }
        destFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
          ?: error("Failed to copy curated cover to app storage.")
      }
    }

  suspend fun deleteWallpaperFile(context: Context, path: String?) =
    withContext(Dispatchers.IO) {
      if (path.isNullOrBlank()) return@withContext
      val appContext = context.applicationContext
      evictCacheForPath(path)
      runCatching {
        val file = File(path)
        val wallpapersDir = File(appContext.filesDir, WALLPAPERS_DIR).canonicalPath
        val legacyFile = File(appContext.filesDir, LEGACY_WALLPAPER_FILENAME).canonicalPath
        val targetCanonical = file.canonicalPath
        if (
          file.exists() &&
            (targetCanonical == legacyFile ||
              targetCanonical.startsWith(wallpapersDir + File.separator))
        ) {
          file.delete()
        }
      }
    }

  suspend fun removeWallpaper(context: Context, currentPath: String?) =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val legacyFile = File(appContext.filesDir, LEGACY_WALLPAPER_FILENAME)
      evictCacheForPath(legacyFile.absolutePath)
      runCatching { if (legacyFile.exists()) legacyFile.delete() }
      deleteWallpaperFile(appContext, currentPath)
    }

  suspend fun saveJournalCoverFromUri(context: Context, journalId: Long, uri: Uri): Result<String> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val dir = File(appContext.filesDir, JOURNAL_COVERS_DIR).apply { mkdirs() }
      importAndSaveImage(
        context = appContext,
        uri = uri,
        destDir = dir,
        baseName = "journal_cover_${journalId}_${System.currentTimeMillis()}_${System.nanoTime()}",
      )
    }

  fun deleteJournalCoverFile(path: String?) {
    if (path.isNullOrBlank() || isAssetPath(path)) return
    evictCacheForPath(path)
    runCatching {
      val file = File(path)
      if (file.exists() && file.absolutePath.contains(JOURNAL_COVERS_DIR)) {
        file.delete()
      }
    }
  }

  suspend fun saveNoteWallpaperFromUri(context: Context, noteId: Long, uri: Uri): Result<String> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val dir = File(appContext.filesDir, NOTE_WALLPAPERS_DIR).apply { mkdirs() }
      importAndSaveImage(
        context = appContext,
        uri = uri,
        destDir = dir,
        baseName = "note_wallpaper_${noteId}_${System.currentTimeMillis()}_${System.nanoTime()}",
      )
    }

  fun deleteNoteWallpaperFile(path: String?) {
    if (path.isNullOrBlank() || isAssetPath(path)) return
    evictCacheForPath(path)
    runCatching {
      val file = File(path)
      if (file.exists() && file.absolutePath.contains(NOTE_WALLPAPERS_DIR)) {
        file.delete()
      }
    }
  }

  fun resolveReadableImageFile(path: String?, context: Context? = null): File? {
    if (path.isNullOrBlank()) return null
    val assetRelPath = resolveAssetRelativePath(path)
    if (assetRelPath != null) {
      val appCtx = context?.applicationContext ?: return null
      val cacheDir = File(appCtx.cacheDir, ASSET_CACHE_DIR).apply { mkdirs() }
      val cachedFile = File(cacheDir, assetRelPath.replace('/', '_'))
      if (cachedFile.exists() && cachedFile.isFile && cachedFile.length() > 0L) {
        return cachedFile
      }
      return runCatching {
        appCtx.assets.open(assetRelPath).use { input ->
          FileOutputStream(cachedFile).use { output -> input.copyTo(output) }
        }
        cachedFile.takeIf { it.exists() && it.length() > 0L }
      }.getOrNull()
    }
    val direct = File(path)
    if (direct.exists() && direct.isFile && direct.length() > 0L) {
      return direct
    }
    val appCtx = context?.applicationContext ?: return null
    val fileName = direct.name
    if (fileName.isBlank()) return null
    val candidates =
      listOf(
        File(File(appCtx.filesDir, JOURNAL_COVERS_DIR), fileName),
        File(File(appCtx.filesDir, NOTE_WALLPAPERS_DIR), fileName),
        File(File(appCtx.filesDir, WALLPAPERS_DIR), fileName),
        File(appCtx.filesDir, fileName),
      )
    return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 0L }
  }

  suspend fun loadImageBitmap(
    path: String?,
    maxDimPx: Int = MAX_IMAGE_DIM_PX,
    context: Context? = null,
  ): ImageBitmap? =
    withContext(Dispatchers.IO) {
      val assetRelPath = resolveAssetRelativePath(path)
      if (assetRelPath != null) {
        val appCtx = context?.applicationContext ?: return@withContext null
        val cacheKey = "asset:$assetRelPath@$maxDimPx"
        bitmapCache.get(cacheKey)?.let { return@withContext it.imageBitmap }
        val bitmap = decodeAssetBounded(appCtx, assetRelPath, maxDimPx) ?: return@withContext null
        val imageBitmap = bitmap.asImageBitmap()
        val bytes = bitmap.allocationByteCount.coerceAtLeast(1024)
        if (bytes <= 12 * 1024 * 1024) {
          bitmapCache.put(cacheKey, CachedBitmapEntry(path!!, imageBitmap, bytes))
        }
        return@withContext imageBitmap
      }

      val file = resolveReadableImageFile(path, context) ?: return@withContext null

      val cacheKey = "${file.absolutePath}@${file.lastModified()}@$maxDimPx"
      bitmapCache.get(cacheKey)?.let { return@withContext it.imageBitmap }

      val bitmap = decodeFileBounded(file, maxDimPx) ?: return@withContext null
      val imageBitmap = bitmap.asImageBitmap()
      val bytes = bitmap.allocationByteCount.coerceAtLeast(1024)
      if (bytes <= 12 * 1024 * 1024) {
        bitmapCache.put(cacheKey, CachedBitmapEntry(file.absolutePath, imageBitmap, bytes))
      }
      imageBitmap
    }

  /**
   * Computes the approximate average RGB colour of an [ImageBitmap] (sampling a sparse grid so it
   * stays fast on UI threads/coroutines) for adaptive LOCKED contrast and AUTO binding colour.
   */
  fun sampleAverageColorArgb(imageBitmap: ImageBitmap?): Int? {
    if (imageBitmap == null) return null
    val w = imageBitmap.width
    val h = imageBitmap.height
    if (w <= 0 || h <= 0) return null
    return runCatching {
      val stepX = (w / 12).coerceAtLeast(1)
      val stepY = (h / 16).coerceAtLeast(1)
      val buffer = IntArray(w * h)
      imageBitmap.readPixels(buffer)
      var sumR = 0L
      var sumG = 0L
      var sumB = 0L
      var count = 0L
      var y = stepY / 2
      while (y < h) {
        val rowOffset = y * w
        var x = stepX / 2
        while (x < w) {
          val pixel = buffer[rowOffset + x]
          sumR += (pixel shr 16) and 0xFF
          sumG += (pixel shr 8) and 0xFF
          sumB += pixel and 0xFF
          count++
          x += stepX
        }
        y += stepY
      }
      if (count == 0L) null
      else {
        val r = (sumR / count).toInt().coerceIn(0, 255)
        val g = (sumG / count).toInt().coerceIn(0, 255)
        val b = (sumB / count).toInt().coerceIn(0, 255)
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
      }
    }.getOrNull()
  }

  fun relativeLuminanceOfArgb(argb: Int): Float {
    fun channel(c: Int): Float {
      val v = c / 255f
      return if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    }
    val r = channel((argb shr 16) and 0xFF)
    val g = channel((argb shr 8) and 0xFF)
    val b = channel(argb and 0xFF)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
  }

  suspend fun loadBlurredPreviewBitmap(
    path: String?,
    maxDimPx: Int = 220,
    blurRadius: Int = 7,
    context: Context? = null,
  ): ImageBitmap? =
    withContext(Dispatchers.IO) {
      val targetDim = maxDimPx.coerceIn(48, THUMBNAIL_MAX_DIM_PX)
      val radius = blurRadius.coerceIn(2, 16)
      val assetRelPath = resolveAssetRelativePath(path)
      if (assetRelPath != null) {
        val appCtx = context?.applicationContext ?: return@withContext null
        val cacheKey = "blur:asset:$assetRelPath@$targetDim@$radius"
        bitmapCache.get(cacheKey)?.let { return@withContext it.imageBitmap }
        val decoded = decodeAssetBounded(appCtx, assetRelPath, targetDim) ?: return@withContext null
        val blurred = blurBitmapInMemory(decoded, radius)
        if (blurred !== decoded && !decoded.isRecycled) {
          decoded.recycle()
        }
        val imageBitmap = blurred.asImageBitmap()
        val bytes = blurred.allocationByteCount.coerceAtLeast(1024)
        if (bytes <= 12 * 1024 * 1024) {
          bitmapCache.put(cacheKey, CachedBitmapEntry(path!!, imageBitmap, bytes))
        }
        return@withContext imageBitmap
      }

      val file = resolveReadableImageFile(path, context) ?: return@withContext null
      val cacheKey = "blur:${file.absolutePath}@${file.lastModified()}@$targetDim@$radius"
      bitmapCache.get(cacheKey)?.let { return@withContext it.imageBitmap }

      val decoded = decodeFileBounded(file, targetDim) ?: return@withContext null
      val blurred = blurBitmapInMemory(decoded, radius)
      if (blurred !== decoded && !decoded.isRecycled) {
        decoded.recycle()
      }
      val imageBitmap = blurred.asImageBitmap()
      val bytes = blurred.allocationByteCount.coerceAtLeast(1024)
      if (bytes <= 12 * 1024 * 1024) {
        bitmapCache.put(cacheKey, CachedBitmapEntry(file.absolutePath, imageBitmap, bytes))
      }
      imageBitmap
    }

  private fun blurBitmapInMemory(source: Bitmap, radius: Int): Bitmap {
    val width = source.width
    val height = source.height
    if (width <= 2 || height <= 2 || radius <= 0) {
      return source.copy(Bitmap.Config.ARGB_8888, false)
    }
    val argbSource =
      if (source.config == Bitmap.Config.ARGB_8888) source
      else source.copy(Bitmap.Config.ARGB_8888, false)
    val pixels = IntArray(width * height)
    val scratch = IntArray(width * height)
    argbSource.getPixels(pixels, 0, width, 0, 0, width, height)
    if (argbSource !== source && !argbSource.isRecycled) {
      argbSource.recycle()
    }

    val effectiveRadius = radius.coerceAtMost(max(width, height).coerceAtLeast(1))
    // Two passes of separable box blur give a smooth Gaussian-like subtle blur in memory only
    repeat(2) {
      boxBlurHorizontal(pixels, scratch, width, height, effectiveRadius)
      boxBlurVertical(scratch, pixels, width, height, effectiveRadius)
    }

    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, width, 0, 0, width, height)
    return out
  }

  private fun boxBlurHorizontal(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
  ) {
    val window = radius * 2 + 1
    for (y in 0 until height) {
      val rowOffset = y * width
      var aSum = 0
      var rSum = 0
      var gSum = 0
      var bSum = 0
      for (dx in -radius..radius) {
        val px = src[rowOffset + dx.coerceIn(0, width - 1)]
        aSum += (px ushr 24) and 0xFF
        rSum += (px ushr 16) and 0xFF
        gSum += (px ushr 8) and 0xFF
        bSum += px and 0xFF
      }
      for (x in 0 until width) {
        val a = (aSum / window).coerceIn(0, 255)
        val r = (rSum / window).coerceIn(0, 255)
        val g = (gSum / window).coerceIn(0, 255)
        val b = (bSum / window).coerceIn(0, 255)
        dst[rowOffset + x] = (a shl 24) or (r shl 16) or (g shl 8) or b

        val removePx = src[rowOffset + (x - radius).coerceIn(0, width - 1)]
        val addPx = src[rowOffset + (x + radius + 1).coerceIn(0, width - 1)]
        aSum += ((addPx ushr 24) and 0xFF) - ((removePx ushr 24) and 0xFF)
        rSum += ((addPx ushr 16) and 0xFF) - ((removePx ushr 16) and 0xFF)
        gSum += ((addPx ushr 8) and 0xFF) - ((removePx ushr 8) and 0xFF)
        bSum += (addPx and 0xFF) - (removePx and 0xFF)
      }
    }
  }

  private fun boxBlurVertical(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
  ) {
    val window = radius * 2 + 1
    for (x in 0 until width) {
      var aSum = 0
      var rSum = 0
      var gSum = 0
      var bSum = 0
      for (dy in -radius..radius) {
        val px = src[dy.coerceIn(0, height - 1) * width + x]
        aSum += (px ushr 24) and 0xFF
        rSum += (px ushr 16) and 0xFF
        gSum += (px ushr 8) and 0xFF
        bSum += px and 0xFF
      }
      for (y in 0 until height) {
        val a = (aSum / window).coerceIn(0, 255)
        val r = (rSum / window).coerceIn(0, 255)
        val g = (gSum / window).coerceIn(0, 255)
        val b = (bSum / window).coerceIn(0, 255)
        dst[y * width + x] = (a shl 24) or (r shl 16) or (g shl 8) or b

        val removePx = src[(y - radius).coerceIn(0, height - 1) * width + x]
        val addPx = src[(y + radius + 1).coerceIn(0, height - 1) * width + x]
        aSum += ((addPx ushr 24) and 0xFF) - ((removePx ushr 24) and 0xFF)
        rSum += ((addPx ushr 16) and 0xFF) - ((removePx ushr 16) and 0xFF)
        gSum += ((addPx ushr 8) and 0xFF) - ((removePx ushr 8) and 0xFF)
        bSum += (addPx and 0xFF) - (removePx and 0xFF)
      }
    }
  }

  fun evictCacheForPath(path: String?) {
    if (path.isNullOrBlank()) return
    val canonical = runCatching { File(path).canonicalPath }.getOrNull()
    val snapshot = bitmapCache.snapshot()
    snapshot.forEach { (key, entry) ->
      if (entry.path == path || (canonical != null && entry.path == canonical)) {
        bitmapCache.remove(key)
      }
    }
  }

  private fun importAndSaveImage(
    context: Context,
    uri: Uri,
    destDir: File,
    baseName: String,
  ): Result<String> = runCatching {
    val stagingDir = File(context.cacheDir, STAGING_DIR).apply { mkdirs() }
    val tempRawFile = File(stagingDir, "raw_${System.nanoTime()}.tmp")
    var stagingDestFile: File? = null

    try {
      destDir.mkdirs()
      ensureSufficientStorage(stagingDir, MIN_REQUIRED_STORAGE_BYTES)
      ensureSufficientStorage(destDir, MIN_REQUIRED_STORAGE_BYTES)
      copyUriToTempFile(context, uri, tempRawFile)
      val bitmap = decodeSampledBitmap(tempRawFile, MAX_IMAGE_DIM_PX)
      try {
        ensureSufficientStorage(destDir, (tempRawFile.length() * 2L).coerceAtLeast(MIN_REQUIRED_STORAGE_BYTES))
        val usePng = bitmap.hasAlpha()
        val ext = if (usePng) "png" else "jpg"
        val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (usePng) 100 else 90

        val destFile = File(destDir, "$baseName.$ext")
        val staging = File(destDir, ".$baseName.${System.nanoTime()}.staging")
        stagingDestFile = staging

        FileOutputStream(staging).use { out ->
          if (!bitmap.compress(format, quality, out)) {
            error("Unable to encode selected image.")
          }
          out.flush()
          runCatching { out.fd.sync() }
        }

        if (!staging.exists() || staging.length() <= 0L) {
          error("Stored image file is empty.")
        }

        val verifyBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(staging.absolutePath, verifyBounds)
        if (verifyBounds.outWidth <= 0 || verifyBounds.outHeight <= 0) {
          error("Stored image verification failed.")
        }

        if (destFile.exists()) {
          destFile.delete()
        }
        if (!staging.renameTo(destFile)) {
          staging.copyTo(destFile, overwrite = true)
          staging.delete()
        }
        stagingDestFile = null
        destFile.absolutePath
      } finally {
        if (!bitmap.isRecycled) {
          bitmap.recycle()
        }
      }
    } finally {
      runCatching { if (tempRawFile.exists()) tempRawFile.delete() }
      runCatching {
        val leftover = stagingDestFile
        if (leftover != null && leftover.exists()) leftover.delete()
      }
    }
  }

  private fun copyUriToTempFile(context: Context, uri: Uri, tempRawFile: File) {
    val inputStream = openUriInputStream(context, uri) ?: error("Unable to open selected image.")
    inputStream.use { input ->
      FileOutputStream(tempRawFile).use { output ->
        val buffer = ByteArray(16 * 1024)
        var totalBytes = 0L
        while (true) {
          val read = input.read(buffer)
          if (read <= 0) break
          totalBytes += read
          if (totalBytes > MAX_IMPORT_BYTES) {
            error("Selected image is too large to import.")
          }
          output.write(buffer, 0, read)
        }
        output.flush()
        if (totalBytes <= 0L) {
          error("Selected image file is empty.")
        }
      }
    }
  }

  private fun openUriInputStream(context: Context, uri: Uri): InputStream? {
    val resolver = context.contentResolver
    runCatching { resolver.openInputStream(uri) }.getOrNull()?.let { return it }
    runCatching {
      resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.createInputStream()
    }.getOrNull()?.let { return it }
    runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }
      .getOrNull()
      ?.let { return it }
    return null
  }

  private fun decodeSampledBitmap(tempFile: File, maxDimPx: Int): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val imageDecoderBitmap =
        runCatching {
          val source = ImageDecoder.createSource(tempFile)
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val srcW = info.size.width
            val srcH = info.size.height
            if (srcW <= 0 || srcH <= 0) {
              error("Selected file has invalid image dimensions.")
            }
            val maxSrc = max(srcW, srcH)
            if (maxSrc > maxDimPx) {
              val scale = maxDimPx.toFloat() / maxSrc.toFloat()
              val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
              val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
              decoder.setTargetSize(targetW, targetH)
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          }
        }.getOrNull()

      if (imageDecoderBitmap != null && imageDecoderBitmap.width > 0 && imageDecoderBitmap.height > 0) {
        return scaleDownIfNeeded(imageDecoderBitmap, maxDimPx)
      }
    }

    return decodeWithBitmapFactory(tempFile, maxDimPx)
  }

  private fun decodeWithBitmapFactory(tempFile: File, maxDimPx: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      error("Selected image could not be decoded.")
    }

    var sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
    var decoded: Bitmap? = null
    var attempts = 0
    while (decoded == null && attempts < 4) {
      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      try {
        decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
        if (decoded == null) break
      } catch (_: OutOfMemoryError) {
        sampleSize *= 2
        attempts++
      }
    }

    val baseBitmap = decoded ?: error("Selected image could not be decoded.")
    val oriented = applyExifOrientationIfNeeded(tempFile, baseBitmap)
    if (oriented !== baseBitmap && !baseBitmap.isRecycled) {
      baseBitmap.recycle()
    }
    return scaleDownIfNeeded(oriented, maxDimPx)
  }

  private fun decodeFileBounded(file: File, maxDimPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
    var attempts = 0
    while (attempts < 4) {
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      try {
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        return scaleDownIfNeeded(bmp, maxDimPx)
      } catch (_: OutOfMemoryError) {
        sampleSize *= 2
        attempts++
      }
    }
    return null
  }

  private fun decodeAssetBounded(context: Context, assetRelPath: String, maxDimPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching {
      context.assets.open(assetRelPath).use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }
    }.onFailure { return null }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
    var attempts = 0
    while (attempts < 4) {
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      try {
        val bmp =
          context.assets.open(assetRelPath).use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
          } ?: return null
        return scaleDownIfNeeded(bmp, maxDimPx)
      } catch (_: OutOfMemoryError) {
        sampleSize *= 2
        attempts++
      } catch (_: Throwable) {
        return null
      }
    }
    return null
  }

  private fun applyExifOrientationIfNeeded(file: File, bitmap: Bitmap): Bitmap {
    val orientation =
      runCatching {
        ExifInterface(file.absolutePath)
          .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
      }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.postScale(-1f, 1f)
      }
      else -> return bitmap
    }

    return runCatching {
      Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimPx: Int): Bitmap {
    val maxSide = max(bitmap.width, bitmap.height)
    if (maxSide <= maxDimPx || maxSide <= 0) return bitmap
    val scale = maxDimPx.toFloat() / maxSide.toFloat()
    val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    if (scaled !== bitmap && !bitmap.isRecycled) {
      bitmap.recycle()
    }
    return scaled
  }

  private const val MIN_REQUIRED_STORAGE_BYTES = 2L * 1024L * 1024L

  private fun ensureSufficientStorage(dir: File, requiredBytes: Long) {
    val target = if (dir.exists()) dir else (dir.parentFile ?: dir)
    val statFs = runCatching { StatFs(target.absolutePath) }.getOrNull()
    val statAvailable =
      statFs?.let {
        val total = runCatching { it.totalBytes }.getOrDefault(0L)
        if (total > 0L) runCatching { it.availableBytes }.getOrNull() else null
      }
    val fileUsable = target.usableSpace.takeIf { it > 0L }
    val available = statAvailable ?: fileUsable ?: return
    if (available < requiredBytes) {
      error("Not enough storage space to save this image.")
    }
  }

  private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    if (width <= 0 || height <= 0 || maxDim <= 0) return 1
    var inSampleSize = 1
    var currentMax = max(width, height)
    while (currentMax / 2 >= maxDim) {
      inSampleSize *= 2
      currentMax /= 2
    }
    return inSampleSize
  }
}
