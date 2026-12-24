package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.example.data.preferences.ThemeMode
import com.example.ui.theme.LocalThemeMode
import com.example.ui.theme.resolveEffectiveThemeMode
import com.example.ui.util.LocalImageStorageHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CoverContrastAnalysis(
  val averageLuminance: Double,
  val isDarkBackground: Boolean,
  val recommendedTextColorArgb: Int,
  val contrastWithCurrentText: Double,
  val needsAdjustment: Boolean,
)

object CoverContrastHelper {

  const val CONTRAST_PROMPT_MESSAGE =
    "Your selected cover may affect text visibility. Would you like to adjust your text colour for better readability?"

  const val HEADER_COVER_SCOPE_PROMPT =
    "Would you like this cover to be the background of your entire app, or only the background of your affirmation card?"

  const val DARK_INK_ARGB: Int = 0xFF1A1C19.toInt()
  const val LIGHT_INK_ARGB: Int = 0xFFF7F5F0.toInt()

  private const val MIN_READABLE_CONTRAST = 3.5

  fun decodeSampledCoverBitmap(
    context: Context,
    path: String,
    reqWidth: Int = 256,
    reqHeight: Int = 256,
  ): Bitmap? {
    if (path.isBlank()) return null
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(context, path)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sampleSize = 1
        while (
          (opts.outWidth / sampleSize) > reqWidth * 2 ||
            (opts.outHeight / sampleSize) > reqHeight * 2
        ) {
          sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        openStream(context, path)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
      }
      .getOrNull()
  }

  private fun openStream(context: Context, path: String) =
    if (path.startsWith(LocalImageStorageHelper.ASSET_URI_PREFIX)) {
      val relPath = path.removePrefix(LocalImageStorageHelper.ASSET_URI_PREFIX)
      context.applicationContext.assets.open(relPath)
    } else {
      val file = File(path)
      if (file.exists() && file.canRead()) file.inputStream() else null
    }

  fun analyzeBitmap(bitmap: Bitmap, currentTextColorArgb: Int): CoverContrastAnalysis {
    val stepX = (bitmap.width / 16).coerceAtLeast(1)
    val stepY = (bitmap.height / 16).coerceAtLeast(1)
    var sumLum = 0.0
    var count = 0
    var y = 0
    while (y < bitmap.height) {
      var x = 0
      while (x < bitmap.width) {
        val pixel = bitmap.getPixel(x, y)
        sumLum += ColorUtils.calculateLuminance(pixel)
        count++
        x += stepX
      }
      y += stepY
    }
    val avgLum = if (count > 0) sumLum / count else 0.5
    val isDark = avgLum < 0.45
    val recommended = if (isDark) LIGHT_INK_ARGB else DARK_INK_ARGB
    if (isRainbowPopColor(currentTextColorArgb)) {
      return CoverContrastAnalysis(
        averageLuminance = avgLum,
        isDarkBackground = isDark,
        recommendedTextColorArgb = recommended,
        contrastWithCurrentText = 7.0,
        needsAdjustment = false,
      )
    }
    val gray = (avgLum * 255).toInt().coerceIn(0, 255)
    val avgColor = android.graphics.Color.rgb(gray, gray, gray)
    val safeInk = normalizeSolidTextColorArgb(currentTextColorArgb)
    val contrast = ColorUtils.calculateContrast(safeInk, avgColor)
    val needsAdjustment = contrast < MIN_READABLE_CONTRAST
    return CoverContrastAnalysis(
      averageLuminance = avgLum,
      isDarkBackground = isDark,
      recommendedTextColorArgb = recommended,
      contrastWithCurrentText = contrast,
      needsAdjustment = needsAdjustment,
    )
  }

  suspend fun analyzeCoverPath(
    context: Context,
    coverPath: String,
    currentTextColorArgb: Int,
  ): CoverContrastAnalysis? =
    withContext(Dispatchers.IO) {
      val bitmap = decodeSampledCoverBitmap(context, coverPath, 96, 96) ?: return@withContext null
      try {
        analyzeBitmap(bitmap, currentTextColorArgb)
      } finally {
        bitmap.recycle()
      }
    }

  fun analyzeBitmapRegions(bitmap: Bitmap): CoverRegionLuminance {
    val stepX = (bitmap.width / 16).coerceAtLeast(1)
    val stepY = (bitmap.height / 16).coerceAtLeast(1)
    val topBound = (bitmap.height * 0.22f).toInt().coerceAtLeast(1)
    val bottomBound = (bitmap.height * 0.78f).toInt().coerceAtMost((bitmap.height - 1).coerceAtLeast(0))

    var sumAll = 0.0
    var countAll = 0
    var sumTop = 0.0
    var countTop = 0
    var sumBottom = 0.0
    var countBottom = 0

    var y = 0
    while (y < bitmap.height) {
      var x = 0
      while (x < bitmap.width) {
        val lum = ColorUtils.calculateLuminance(bitmap.getPixel(x, y))
        sumAll += lum
        countAll++
        if (y < topBound) {
          sumTop += lum
          countTop++
        }
        if (y >= bottomBound) {
          sumBottom += lum
          countBottom++
        }
        x += stepX
      }
      y += stepY
    }
    val allDark = (if (countAll > 0) sumAll / countAll else 0.5) < 0.45
    val topDark = (if (countTop > 0) sumTop / countTop else 0.5) < 0.45
    val bottomDark = (if (countBottom > 0) sumBottom / countBottom else 0.5) < 0.45
    return CoverRegionLuminance(
      overallDark = allDark,
      topDark = topDark,
      bottomDark = bottomDark,
    )
  }

  suspend fun analyzeCoverRegions(
    context: Context,
    coverPath: String,
  ): CoverRegionLuminance? =
    withContext(Dispatchers.IO) {
      val bitmap = decodeSampledCoverBitmap(context, coverPath, 96, 96) ?: return@withContext null
      try {
        analyzeBitmapRegions(bitmap)
      } finally {
        bitmap.recycle()
      }
    }

  fun recommendedColorFor(
    context: Context,
    coverPath: String,
    fallback: Color,
  ): Color {
    val bitmap = decodeSampledCoverBitmap(context, coverPath, 64, 64) ?: return fallback
    return try {
      Color(analyzeBitmap(bitmap, fallback.toArgb()).recommendedTextColorArgb)
    } finally {
      bitmap.recycle()
    }
  }
}

data class CoverRegionLuminance(
  val overallDark: Boolean,
  val topDark: Boolean,
  val bottomDark: Boolean,
)

@Composable
fun CoverContrastPromptDialog(
  recommendedColorArgb: Int,
  onAccept: (Int) -> Unit,
  onDecline: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDecline,
    title = { Text("Adjust text colour?") },
    text = {
      Text(
        text = CoverContrastHelper.CONTRAST_PROMPT_MESSAGE,
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = { onAccept(recommendedColorArgb) },
        modifier = Modifier.testTag("contrast_prompt_accept_button"),
      ) {
        Text("Adjust Text Colour")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDecline,
        modifier = Modifier.testTag("contrast_prompt_decline_button"),
      ) {
        Text("Keep current")
      }
    },
  )
}

@Composable
fun AffirmationHeaderCoverScopeDialog(
  onApplyToEntireApp: () -> Unit,
  onApplyToAffirmationOnly: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Where should this cover appear?") },
    text = {
      Text(
        text = CoverContrastHelper.HEADER_COVER_SCOPE_PROMPT,
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = onApplyToAffirmationOnly,
        modifier = Modifier.testTag("header_cover_scope_affirmation"),
      ) {
        Text("Affirmation")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onApplyToEntireApp,
        modifier = Modifier.testTag("header_cover_scope_entire_app"),
      ) {
        Text("Entire app background/theme")
      }
    },
  )
}

private tailrec fun Context.findActivityOrNull(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
  }

@Composable
fun CoverSystemBarsEffect(
  coverActive: Boolean,
  topDark: Boolean,
  bottomDark: Boolean,
) {
  val view = LocalView.current
  val context = LocalContext.current
  val themeMode = LocalThemeMode.current
  val systemDark = isSystemInDarkTheme()
  val effectiveMode = resolveEffectiveThemeMode(themeMode, systemDark)
  val themeExpectsLightBars =
    effectiveMode == ThemeMode.LIGHT || effectiveMode == ThemeMode.PAPER_WHITE

  DisposableEffect(coverActive, topDark, bottomDark, themeExpectsLightBars) {
    val window = context.findActivityOrNull()?.window
    if (coverActive && window != null && !view.isInEditMode) {
      runCatching {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !topDark
        controller.isAppearanceLightNavigationBars = !bottomDark
      }
    }
    onDispose {
      val disposeWindow = context.findActivityOrNull()?.window
      if (disposeWindow != null && !view.isInEditMode) {
        runCatching {
          val controller = WindowCompat.getInsetsController(disposeWindow, view)
          controller.isAppearanceLightStatusBars = themeExpectsLightBars
          controller.isAppearanceLightNavigationBars = themeExpectsLightBars
        }
      }
    }
  }
}
