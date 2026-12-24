package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.NotebookBindingConfig
import com.example.data.preferences.ThemeMode

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.LIGHT }
val LocalAppFontFamily = staticCompositionLocalOf { AppFontFamily.SERIF }
val LocalAppFontWeight = staticCompositionLocalOf { AppFontWeight.REGULAR }
val LocalAppAccentPreset = staticCompositionLocalOf { AppAccentPreset.FOREST_GREEN }
val LocalNotebookRimEnabled = staticCompositionLocalOf { true }
val LocalNotebookBindingConfig = staticCompositionLocalOf { NotebookBindingConfig() }

private val LightColorScheme =
  lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
  )

private val PaperWhiteColorScheme =
  lightColorScheme(
    primary = PaperWhitePrimary,
    onPrimary = PaperWhiteOnPrimary,
    primaryContainer = PaperWhitePrimaryContainer,
    onPrimaryContainer = PaperWhiteOnPrimaryContainer,
    secondary = PaperWhiteSecondary,
    onSecondary = PaperWhiteOnSecondary,
    secondaryContainer = PaperWhiteSecondaryContainer,
    onSecondaryContainer = PaperWhiteOnSecondaryContainer,
    background = PaperWhiteBackground,
    onBackground = PaperWhiteOnBackground,
    surface = PaperWhiteSurface,
    onSurface = PaperWhiteOnBackground,
    surfaceVariant = PaperWhiteSurfaceContainer,
    onSurfaceVariant = PaperWhiteOnSurfaceVariant,
    surfaceContainerLowest = PaperWhiteSurface,
    surfaceContainerLow = PaperWhiteSurfaceLow,
    surfaceContainer = PaperWhiteSurfaceContainer,
    surfaceContainerHigh = PaperWhiteSurfaceHigh,
    outline = PaperWhiteOutline,
    outlineVariant = PaperWhiteOutlineVariant,
    error = PaperWhiteError,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceLowest,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkErrorColor,
  )

private val BlackColorScheme =
  darkColorScheme(
    primary = BlackPrimary,
    onPrimary = BlackOnPrimary,
    primaryContainer = BlackPrimaryContainer,
    onPrimaryContainer = BlackOnPrimaryContainer,
    secondary = BlackSecondary,
    onSecondary = BlackOnSecondary,
    secondaryContainer = BlackSecondaryContainer,
    onSecondaryContainer = BlackOnSecondaryContainer,
    background = BlackBackground,
    onBackground = BlackOnBackground,
    surface = BlackSurface,
    onSurface = BlackOnBackground,
    surfaceVariant = BlackSurfaceContainer,
    onSurfaceVariant = BlackOnSurfaceVariant,
    surfaceContainerLowest = BlackSurface,
    surfaceContainerLow = BlackSurfaceLow,
    surfaceContainer = BlackSurfaceContainer,
    surfaceContainerHigh = BlackSurfaceHigh,
    outline = BlackOutline,
    outlineVariant = BlackOutlineVariant,
    error = BlackErrorColor,
  )

private val TransparentColorScheme =
  darkColorScheme(
    primary = TransparentPrimary,
    onPrimary = TransparentOnPrimary,
    primaryContainer = TransparentPrimaryContainer,
    onPrimaryContainer = TransparentOnPrimaryContainer,
    secondary = TransparentSecondary,
    onSecondary = TransparentOnSecondary,
    secondaryContainer = TransparentSecondaryContainer,
    onSecondaryContainer = TransparentOnSecondaryContainer,
    background = TransparentBackground,
    onBackground = TransparentOnBackground,
    surface = TransparentSurface,
    onSurface = TransparentOnBackground,
    surfaceVariant = TransparentSurfaceContainer,
    onSurfaceVariant = TransparentOnSurfaceVariant,
    surfaceContainerLowest = TransparentBackground,
    surfaceContainerLow = TransparentSurfaceLow,
    surfaceContainer = TransparentSurfaceContainer,
    surfaceContainerHigh = TransparentSurfaceHigh,
    outline = TransparentOutline,
    outlineVariant = TransparentOutlineVariant,
    error = TransparentErrorColor,
  )

val MandMsShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
  )

fun resolveEffectiveThemeMode(themeMode: ThemeMode, systemIsDark: Boolean): ThemeMode =
  if (themeMode == ThemeMode.FOLLOW_SYSTEM) {
    if (systemIsDark) ThemeMode.DARK else ThemeMode.LIGHT
  } else {
    themeMode
  }

fun resolveAccentColorArgb(
  accentPreset: AppAccentPreset,
  customAccentColorArgb: Int,
  isDarkTheme: Boolean,
): Int =
  when {
    accentPreset == AppAccentPreset.CUSTOM -> customAccentColorArgb
    isDarkTheme -> accentPreset.primaryDarkArgb
    else -> accentPreset.primaryLightArgb
  }

fun applyAccentToColorScheme(
  base: ColorScheme,
  accentPreset: AppAccentPreset,
  customAccentColorArgb: Int,
  effectiveMode: ThemeMode,
): ColorScheme {
  val isDark = effectiveMode == ThemeMode.DARK || effectiveMode == ThemeMode.BLACK || effectiveMode == ThemeMode.TRANSPARENT
  val rawAccent = Color(resolveAccentColorArgb(accentPreset, customAccentColorArgb, isDark))

  // Ensure accessible primary contrast while preserving genuine blue, green, and Coffee Brown hue.
  val safePrimary =
    when {
      effectiveMode == ThemeMode.TRANSPARENT && accentPreset == AppAccentPreset.FOREST_GREEN ->
        base.primary
      effectiveMode == ThemeMode.BLACK && rawAccent.luminance() < 0.25f ->
        lerp(rawAccent, Color.White, 0.58f)
      isDark && rawAccent.luminance() < 0.25f ->
        lerp(rawAccent, Color.White, 0.55f)
      !isDark && rawAccent.luminance() > 0.58f ->
        lerp(rawAccent, Color(0xFF1A1816), 0.42f)
      else -> rawAccent
    }

  val onPrimary = if (safePrimary.luminance() > 0.46f) Color(0xFF141416) else Color(0xFFFFFFFF)

  val primaryContainer =
    when (effectiveMode) {
      ThemeMode.TRANSPARENT -> safePrimary.copy(alpha = 0.26f)
      ThemeMode.BLACK -> lerp(Color(0xFF0A0A0A), safePrimary, 0.22f)
      ThemeMode.DARK -> lerp(Color(0xFF1F2125), safePrimary, 0.24f)
      ThemeMode.PAPER_WHITE -> lerp(PaperWhiteBackground, safePrimary, 0.14f)
      ThemeMode.LIGHT, ThemeMode.FOLLOW_SYSTEM -> lerp(Color.White, safePrimary, 0.13f)
    }
  val onPrimaryContainer =
    if (isDark) {
      if (effectiveMode == ThemeMode.TRANSPARENT) Color.White
      else lerp(safePrimary, Color.White, 0.72f)
    } else {
      lerp(safePrimary, Color(0xFF141416), 0.48f)
    }

  return base.copy(
    primary = safePrimary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    surfaceTint = Color.Transparent,
  )
}

@Composable
fun MandMsTheme(
  themeMode: ThemeMode = ThemeMode.LIGHT,
  appFontFamily: AppFontFamily = AppFontFamily.SERIF,
  appFontWeight: AppFontWeight = AppFontWeight.REGULAR,
  accentPreset: AppAccentPreset = AppAccentPreset.FOREST_GREEN,
  customAccentColorArgb: Int = AppAccentPreset.FOREST_GREEN.primaryLightArgb,
  notebookRimEnabled: Boolean = true,
  notebookBindingConfig: NotebookBindingConfig = NotebookBindingConfig(enabled = notebookRimEnabled),
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val effectiveMode = resolveEffectiveThemeMode(themeMode, systemDark)
  val baseColorScheme =
    when (effectiveMode) {
      ThemeMode.LIGHT -> LightColorScheme
      ThemeMode.PAPER_WHITE -> PaperWhiteColorScheme
      ThemeMode.DARK -> DarkColorScheme
      ThemeMode.BLACK -> BlackColorScheme
      ThemeMode.TRANSPARENT -> TransparentColorScheme
      ThemeMode.FOLLOW_SYSTEM -> if (systemDark) DarkColorScheme else LightColorScheme
    }
  val colorScheme =
    remember(baseColorScheme, accentPreset, customAccentColorArgb, effectiveMode) {
      applyAccentToColorScheme(baseColorScheme, accentPreset, customAccentColorArgb, effectiveMode)
    }
  val typography =
    remember(appFontFamily, appFontWeight) {
      buildMandMsTypography(appFontFamily, appFontWeight)
    }

  CompositionLocalProvider(
    LocalThemeMode provides effectiveMode,
    LocalAppFontFamily provides appFontFamily,
    LocalAppFontWeight provides appFontWeight,
    LocalAppAccentPreset provides accentPreset,
    LocalNotebookRimEnabled provides notebookBindingConfig.enabled,
    LocalNotebookBindingConfig provides notebookBindingConfig,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = MandMsShapes,
      content = content,
    )
  }
}

