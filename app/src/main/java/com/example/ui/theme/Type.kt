package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.WidgetFontFamily

val LoraFontFamily = FontFamily(Font(R.font.lora, FontWeight.Normal))
val PlusJakartaSansFontFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val DmSansFontFamily = FontFamily(Font(R.font.dm_sans, FontWeight.Normal))
val SpaceGroteskFontFamily = FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))
val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
val NunitoFontFamily = FontFamily(Font(R.font.nunito, FontWeight.Normal))
val PlayfairDisplayFontFamily = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
val CaveatFontFamily = FontFamily(Font(R.font.caveat, FontWeight.Normal))
val PatrickHandFontFamily = FontFamily(Font(R.font.patrick_hand, FontWeight.Normal))
val IndieFlowerFontFamily = FontFamily(Font(R.font.indie_flower, FontWeight.Normal))
val FredokaFontFamily = FontFamily(Font(R.font.fredoka, FontWeight.Normal))
val ChewyFontFamily = FontFamily(Font(R.font.chewy, FontWeight.Normal))
val BangersFontFamily = FontFamily(Font(R.font.bangers, FontWeight.Normal))
val GloriaHallelujahFontFamily = FontFamily(Font(R.font.gloria_hallelujah, FontWeight.Normal))
val PacificoFontFamily = FontFamily(Font(R.font.pacifico, FontWeight.Normal))
val CinzelDecorativeFontFamily = FontFamily(Font(R.font.cinzel_decorative, FontWeight.Normal))
val SpecialEliteFontFamily = FontFamily(Font(R.font.special_elite, FontWeight.Normal))

fun composeFontFamilyFor(widgetFontFamily: WidgetFontFamily): FontFamily =
  composeFontFamilyFor(widgetFontFamily.toAppFontFamily())

fun composeFontFamilyFor(appFontFamily: AppFontFamily): FontFamily {
  return runCatching {
      when (appFontFamily) {
        AppFontFamily.SERIF -> LoraFontFamily
        AppFontFamily.SANS_SERIF -> PlusJakartaSansFontFamily
        AppFontFamily.DM_SANS -> DmSansFontFamily
        AppFontFamily.SPACE_GROTESK -> SpaceGroteskFontFamily
        AppFontFamily.MONOSPACED -> JetBrainsMonoFontFamily
        AppFontFamily.ROUNDED -> NunitoFontFamily
        AppFontFamily.ELEGANT_SERIF -> PlayfairDisplayFontFamily
        AppFontFamily.CAVEAT -> CaveatFontFamily
        AppFontFamily.PATRICK_HAND -> PatrickHandFontFamily
        AppFontFamily.INDIE_FLOWER -> IndieFlowerFontFamily
        AppFontFamily.FREDOKA -> FredokaFontFamily
        AppFontFamily.CHEWY -> ChewyFontFamily
        AppFontFamily.BANGERS -> BangersFontFamily
        AppFontFamily.GLORIA_HALLELUJAH -> GloriaHallelujahFontFamily
        AppFontFamily.PACIFICO -> PacificoFontFamily
        AppFontFamily.CINZEL_DECORATIVE -> CinzelDecorativeFontFamily
        AppFontFamily.SPECIAL_ELITE -> SpecialEliteFontFamily
      }
    }
    .getOrElse { FontFamily.SansSerif }
}

private fun resolveTierWeight(base: AppFontWeight, offsetSteps: Int = 0): FontWeight {
  val weights = listOf(
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold,
  )
  val baseIndex =
    when (base) {
      AppFontWeight.LIGHT -> 0
      AppFontWeight.REGULAR -> 1
      AppFontWeight.MEDIUM -> 2
      AppFontWeight.SEMI_BOLD -> 3
      AppFontWeight.BOLD -> 4
    }
  return weights[(baseIndex + offsetSteps).coerceIn(0, weights.lastIndex)]
}

fun buildMandMsTypography(
  appFontFamily: AppFontFamily = AppFontFamily.SERIF,
  appFontWeight: AppFontWeight = AppFontWeight.REGULAR,
): Typography {
  val family = composeFontFamilyFor(appFontFamily)
  val isExpressiveDisplay =
    appFontFamily == AppFontFamily.BANGERS ||
      appFontFamily == AppFontFamily.PACIFICO ||
      appFontFamily == AppFontFamily.CINZEL_DECORATIVE
  val letterSpacingAdjust = if (appFontFamily == AppFontFamily.BANGERS) 0.6.sp else 0.sp
  val bodyWeight = resolveTierWeight(appFontWeight, 0)
  val headingWeight = resolveTierWeight(appFontWeight, 1)

  return Typography(
    displaySmall =
      TextStyle(
        fontFamily = family,
        fontWeight = bodyWeight,
        fontSize = 32.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.15).sp,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = family,
        fontWeight = headingWeight,
        fontSize = 26.sp,
        lineHeight = 36.sp,
        letterSpacing = letterSpacingAdjust,
      ),
    headlineSmall =
      TextStyle(
        fontFamily = family,
        fontWeight = bodyWeight,
        fontSize = 22.sp,
        lineHeight = 32.sp,
        letterSpacing = letterSpacingAdjust,
      ),
    titleLarge =
      TextStyle(
        fontFamily = family,
        fontWeight = headingWeight,
        fontSize = 20.sp,
        lineHeight = 30.sp,
        letterSpacing = letterSpacingAdjust,
      ),
    titleMedium =
      TextStyle(
        fontFamily = family,
        fontWeight = headingWeight,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = (if (isExpressiveDisplay) 0.4 else 0.1).sp,
      ),
    titleSmall =
      TextStyle(
        fontFamily = family,
        fontWeight = headingWeight,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (if (isExpressiveDisplay) 0.35 else 0.1).sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = family,
        fontWeight = bodyWeight,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        letterSpacing = (if (isExpressiveDisplay) 0.45 else 0.2).sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = family,
        fontWeight = bodyWeight,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        letterSpacing = (if (isExpressiveDisplay) 0.35 else 0.15).sp,
      ),
    bodySmall =
      TextStyle(
        fontFamily = family,
        fontWeight = bodyWeight,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = (if (isExpressiveDisplay) 0.3 else 0.15).sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = family,
        fontWeight = headingWeight,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (if (isExpressiveDisplay) 0.4 else 0.1).sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = family,
        fontWeight = resolveTierWeight(appFontWeight, 0),
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.4.sp,
      ),
    labelSmall =
      TextStyle(
        fontFamily = family,
        fontWeight = resolveTierWeight(appFontWeight, 0),
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.5.sp,
      ),
  )
}

val MandMsTypography = buildMandMsTypography(AppFontFamily.SERIF)
