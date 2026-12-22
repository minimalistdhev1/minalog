package com.example.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TransparentWallpaperConfig
import com.example.ui.util.LocalImageStorageHelper

@Composable
fun AppThemeBackdrop(
  themeMode: ThemeMode,
  wallpaperConfig: TransparentWallpaperConfig,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Box(modifier = modifier.fillMaxSize()) {
    if (themeMode == ThemeMode.TRANSPARENT) {
      val context = LocalContext.current.applicationContext
      var loadedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

      LaunchedEffect(wallpaperConfig.filePath, wallpaperConfig.version) {
        val path = wallpaperConfig.filePath
        if (path.isNullOrBlank()) {
          loadedBitmap = null
        } else {
          loadedBitmap =
            LocalImageStorageHelper.loadImageBitmap(
              path = path,
              maxDimPx = LocalImageStorageHelper.MAX_IMAGE_DIM_PX,
              context = context,
            )
        }
      }

      val bitmap = loadedBitmap
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().testTag("transparent_theme_wallpaper_image"),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color(0x940D1116), Color(0x88101419), Color(0x9C0D1116))
                )
              )
        )
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color(0xFF13181E), Color(0xFF1B232C), Color(0xFF14181E))
                )
              )
              .testTag("transparent_theme_default_backdrop")
        )
      }
    }

    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
      content = content,
    )
  }
}
