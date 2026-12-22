package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import androidx.annotation.FontRes
import androidx.annotation.LayoutRes
import androidx.core.content.res.ResourcesCompat
import com.example.MainActivity
import com.example.MandMsApplication
import com.example.R
import com.example.data.local.NoteEntity
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetFontWeight
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.preferences.WidgetSourceMode
import com.example.data.preferences.WidgetTextAlignment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AffirmationWidgetProvider : AppWidgetProvider() {

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
      val pendingResult: PendingResult? = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          AffirmationWidgetUpdater.updateAllWidgets(context)
        } finally {
          pendingResult?.finish()
        }
      }
    }
  }

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pendingResult: PendingResult? = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        for (appWidgetId in appWidgetIds) {
          AffirmationWidgetUpdater.updateWidget(context, appWidgetManager, appWidgetId)
        }
      } finally {
        pendingResult?.finish()
      }
    }
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) {
    val pendingResult: PendingResult? = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        AffirmationWidgetUpdater.updateWidget(
          context = context,
          appWidgetManager = appWidgetManager,
          appWidgetId = appWidgetId,
          optionsOverride = newOptions,
        )
      } finally {
        pendingResult?.finish()
      }
    }
  }

  override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
    val app = context.applicationContext as? MandMsApplication ?: return
    val pendingResult: PendingResult? = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val prefs = app.container.preferencesRepository
        val count = minOf(oldWidgetIds.size, newWidgetIds.size)
        for (i in 0 until count) {
          val oldId = oldWidgetIds[i]
          val newId = newWidgetIds[i]
          if (oldId != newId) {
            val existingConfig = prefs.getWidgetConfig(oldId)
            prefs.setWidgetConfig(newId, existingConfig)
            prefs.clearWidgetPreferences(oldId)
          }
        }
        val manager = AppWidgetManager.getInstance(context)
        for (newId in newWidgetIds) {
          AffirmationWidgetUpdater.updateWidget(context, manager, newId)
        }
      } finally {
        pendingResult?.finish()
      }
    }
  }

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    val app = context.applicationContext as? MandMsApplication ?: return
    val pendingResult: PendingResult? = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        for (appWidgetId in appWidgetIds) {
          app.container.preferencesRepository.clearWidgetPreferences(appWidgetId)
        }
      } finally {
        pendingResult?.finish()
      }
    }
  }
}

data class FittedWidgetText(
  val text: String,
  val textSizeSp: Float,
  val maxLines: Int? = null,
)

data class WidgetPresetGeometry(
  val paddingHorizontalDp: Int,
  val paddingVerticalDp: Int,
  val targetWidthDp: Int,
  val targetHeightDp: Int,
)

object AffirmationWidgetUpdater {

  const val EXTRA_OPEN_NOTE_ID = "extra_open_note_id"
  const val EXTRA_OPEN_AFFIRMATIONS = "extra_open_affirmations"
  private const val MIN_ADAPTIVE_TEXT_SIZE_SP = 12f

  @Volatile internal var lastUpdateThread: Thread? = null

  suspend fun updateWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    optionsOverride: Bundle? = null,
  ) =
    withContext(Dispatchers.IO) {
      lastUpdateThread = Thread.currentThread()
      val app = context.applicationContext as? MandMsApplication ?: return@withContext
      val prefs = app.container.preferencesRepository
      val config = prefs.getWidgetConfig(appWidgetId)
      val selectedAffirmationId = prefs.selectedAffirmationId.first()

      val note =
        app.container.noteRepository
          .getWidgetContent(
            mode = config.sourceMode,
            specificNoteId = config.specificNoteId,
            selectedAffirmationId = selectedAffirmationId,
          )
          .getOrNull()

      val widgetOptions =
        optionsOverride ?: runCatching { appWidgetManager.getAppWidgetOptions(appWidgetId) }.getOrNull()

      val views = buildRemoteViews(context, appWidgetId, config, note, widgetOptions)
      runCatching { appWidgetManager.updateAppWidget(appWidgetId, views) }
    }

  @LayoutRes
  fun layoutResFor(fontFamily: WidgetFontFamily, fontWeight: WidgetFontWeight): Int {
    return when (fontFamily) {
      WidgetFontFamily.SANS_SERIF ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_sans_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_sans_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_sans_bold
        }
      WidgetFontFamily.SERIF ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_serif_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_serif_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_serif_bold
        }
      WidgetFontFamily.DM_SANS ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_dm_sans_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_dm_sans_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_dm_sans_bold
        }
      WidgetFontFamily.SPACE_GROTESK ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_space_grotesk_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_space_grotesk_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_space_grotesk_bold
        }
      WidgetFontFamily.MONOSPACED ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_mono_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_mono_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_mono_bold
        }
      WidgetFontFamily.ROUNDED ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_rounded_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_rounded_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_rounded_bold
        }
      WidgetFontFamily.CAVEAT ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_caveat_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_caveat_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_caveat_bold
        }
      WidgetFontFamily.PATRICK_HAND ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_patrick_hand_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_patrick_hand_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_patrick_hand_bold
        }
      WidgetFontFamily.INDIE_FLOWER ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_indie_flower_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_indie_flower_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_indie_flower_bold
        }
      WidgetFontFamily.FREDOKA ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_fredoka_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_fredoka_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_fredoka_bold
        }
      WidgetFontFamily.CHEWY ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_chewy_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_chewy_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_chewy_bold
        }
      WidgetFontFamily.BANGERS ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_bangers_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_bangers_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_bangers_bold
        }
      WidgetFontFamily.GLORIA_HALLELUJAH ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_gloria_hallelujah_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_gloria_hallelujah_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_gloria_hallelujah_bold
        }
      WidgetFontFamily.ELEGANT_SERIF ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_elegant_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_elegant_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_elegant_bold
        }
      WidgetFontFamily.PACIFICO ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_pacifico_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_pacifico_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_pacifico_bold
        }
      WidgetFontFamily.CINZEL_DECORATIVE ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_cinzel_decorative_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_cinzel_decorative_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_cinzel_decorative_bold
        }
      WidgetFontFamily.SPECIAL_ELITE ->
        when (fontWeight) {
          WidgetFontWeight.REGULAR -> R.layout.widget_affirmation_special_elite_regular
          WidgetFontWeight.MEDIUM -> R.layout.widget_affirmation_special_elite_medium
          WidgetFontWeight.BOLD -> R.layout.widget_affirmation_special_elite_bold
        }
    }
  }

  @FontRes
  fun fontResFor(fontFamily: WidgetFontFamily): Int {
    return when (fontFamily) {
      WidgetFontFamily.SANS_SERIF -> R.font.plus_jakarta_sans
      WidgetFontFamily.SERIF -> R.font.lora
      WidgetFontFamily.DM_SANS -> R.font.dm_sans
      WidgetFontFamily.SPACE_GROTESK -> R.font.space_grotesk
      WidgetFontFamily.MONOSPACED -> R.font.jetbrains_mono
      WidgetFontFamily.ROUNDED -> R.font.nunito
      WidgetFontFamily.CAVEAT -> R.font.caveat
      WidgetFontFamily.PATRICK_HAND -> R.font.patrick_hand
      WidgetFontFamily.INDIE_FLOWER -> R.font.indie_flower
      WidgetFontFamily.FREDOKA -> R.font.fredoka
      WidgetFontFamily.CHEWY -> R.font.chewy
      WidgetFontFamily.BANGERS -> R.font.bangers
      WidgetFontFamily.GLORIA_HALLELUJAH -> R.font.gloria_hallelujah
      WidgetFontFamily.ELEGANT_SERIF -> R.font.playfair_display
      WidgetFontFamily.PACIFICO -> R.font.pacifico
      WidgetFontFamily.CINZEL_DECORATIVE -> R.font.cinzel_decorative
      WidgetFontFamily.SPECIAL_ELITE -> R.font.special_elite
    }
  }

  fun gravityFor(alignment: WidgetTextAlignment): Int {
    return when (alignment) {
      WidgetTextAlignment.LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
      WidgetTextAlignment.CENTRE -> Gravity.CENTER
      WidgetTextAlignment.RIGHT -> Gravity.END or Gravity.CENTER_VERTICAL
    }
  }

  fun resolveDisplayText(
    context: Context,
    config: WidgetInstanceConfig,
    note: NoteEntity?,
  ): String {
    if (note?.isProtected == true) {
      return context.getString(R.string.widget_protected_note_fallback)
    }
    return when {
      note != null && config.sourceMode == WidgetSourceMode.DAILY_AFFIRMATION -> {
        note.content.ifBlank { note.title }
      }
      note != null -> {
        if (note.title.isNotBlank() && note.content.isNotBlank()) {
          "${note.title}\n${note.content}"
        } else {
          note.title.ifBlank { note.content }
        }
      }
      config.sourceMode == WidgetSourceMode.SPECIFIC_NOTE -> {
        context.getString(R.string.widget_removed_note_fallback)
      }
      else -> {
        context.getString(R.string.widget_default_affirmation)
      }
    }.ifBlank { context.getString(R.string.widget_default_affirmation) }
  }

  fun computePresetGeometry(
    config: WidgetInstanceConfig,
    widgetOptions: Bundle?,
  ): WidgetPresetGeometry {
    val optW = widgetOptions?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
    val optH = widgetOptions?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0

    val hasCard = config.appearanceMode != WidgetAppearanceMode.NO_BACKGROUND

    return when (config.layoutPreset) {
      WidgetLayoutPreset.DEFAULT -> {
        val padH = if (hasCard) 14 else 0
        val padV = if (hasCard) 12 else 0
        WidgetPresetGeometry(
          paddingHorizontalDp = padH,
          paddingVerticalDp = padV,
          targetWidthDp = optW,
          targetHeightDp = optH,
        )
      }
      WidgetLayoutPreset.SMALL_SQUARE -> {
        val padH = if (hasCard) 10 else 6
        val padV = if (hasCard) 10 else 6
        val baseW = if (optW > 0) optW.coerceAtMost(130) else 120
        val baseH = if (optH > 0) optH.coerceAtMost(130) else 120
        val sq = minOf(baseW, baseH)
        WidgetPresetGeometry(padH, padV, sq, sq)
      }
      WidgetLayoutPreset.MEDIUM_SQUARE -> {
        val padH = if (hasCard) 16 else 10
        val padV = if (hasCard) 16 else 10
        val baseW = if (optW > 0) optW.coerceAtMost(195) else 185
        val baseH = if (optH > 0) optH.coerceAtMost(195) else 185
        val sq = minOf(baseW, baseH)
        WidgetPresetGeometry(padH, padV, sq, sq)
      }
      WidgetLayoutPreset.LARGE_SQUARE -> {
        val padH = if (hasCard) 20 else 14
        val padV = if (hasCard) 20 else 14
        val baseW = if (optW > 0) optW.coerceAtMost(265) else 250
        val baseH = if (optH > 0) optH.coerceAtMost(265) else 250
        val sq = minOf(baseW, baseH)
        WidgetPresetGeometry(padH, padV, sq, sq)
      }
      WidgetLayoutPreset.RECTANGULAR -> {
        val padH = if (hasCard) 20 else 12
        val padV = if (hasCard) 12 else 6
        val rectW = if (optW > 0) optW else 280
        val rectH = if (optH > 0) optH.coerceAtMost(136) else 120
        WidgetPresetGeometry(padH, padV, rectW, rectH)
      }
    }
  }

  fun fitTextToWidgetBounds(
    context: Context,
    text: String,
    config: WidgetInstanceConfig,
    widgetOptions: Bundle?,
  ): FittedWidgetText {
    val preferredSizeSp = config.textSizeSp.coerceIn(12f, 32f)
    val geometry = computePresetGeometry(config, widgetOptions)
    val effectiveW = geometry.targetWidthDp
    val effectiveH = geometry.targetHeightDp
    if (effectiveW <= 0 || effectiveH <= 0) {
      return FittedWidgetText(text = text, textSizeSp = preferredSizeSp, maxLines = null)
    }

    val innerWidthDp = (effectiveW - geometry.paddingHorizontalDp * 2).coerceAtLeast(36)
    val innerHeightDp = (effectiveH - geometry.paddingVerticalDp * 2 - 4).coerceAtLeast(32)

    val metrics = context.resources.displayMetrics
    val availableWidthPx =
      TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, innerWidthDp.toFloat(), metrics)
        .toInt()
        .coerceAtLeast(1)
    val availableHeightPx =
      TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, innerHeightDp.toFloat(), metrics)
        .toInt()
        .coerceAtLeast(1)

    val baseTypeface =
      runCatching { ResourcesCompat.getFont(context, fontResFor(config.fontFamily)) }.getOrNull()
        ?: Typeface.DEFAULT
    val styledTypeface =
      if (config.fontWeight == WidgetFontWeight.BOLD) {
        Typeface.create(baseTypeface, Typeface.BOLD)
      } else {
        baseTypeface
      }

    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = styledTypeface }

    fun measureLayout(sizeSp: Float, source: String): StaticLayout {
      paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
      return StaticLayout.Builder.obtain(source, 0, source.length, paint, availableWidthPx)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.25f)
        .setIncludePad(true)
        .build()
    }

    var candidateSp = preferredSizeSp
    var layout = measureLayout(candidateSp, text)

    while (layout.height > availableHeightPx && candidateSp > MIN_ADAPTIVE_TEXT_SIZE_SP) {
      candidateSp = (candidateSp - 1f).coerceAtLeast(MIN_ADAPTIVE_TEXT_SIZE_SP)
      layout = measureLayout(candidateSp, text)
    }

    if (layout.height <= availableHeightPx) {
      return FittedWidgetText(text = text, textSizeSp = candidateSp, maxLines = null)
    }

    var lastFittingLine = 0
    for (line in 0 until layout.lineCount) {
      if (layout.getLineBottom(line) <= availableHeightPx) {
        lastFittingLine = line
      } else {
        break
      }
    }
    val maxFittingLines = (lastFittingLine + 1).coerceAtLeast(1)
    val clippedText =
      if (maxFittingLines < layout.lineCount) {
        val rawEnd = layout.getLineEnd(lastFittingLine).coerceAtMost(text.length)
        val trimmed = text.substring(0, rawEnd).trimEnd()
        if (trimmed.length > 1 && rawEnd < text.length) {
          trimmed.dropLast(1).trimEnd() + "…"
        } else {
          trimmed
        }
      } else {
        text
      }

    return FittedWidgetText(
      text = clippedText.ifBlank { text },
      textSizeSp = candidateSp,
      maxLines = maxFittingLines,
    )
  }

  fun buildRemoteViews(
    context: Context,
    appWidgetId: Int,
    config: WidgetInstanceConfig,
    note: NoteEntity?,
    widgetOptions: Bundle? = null,
  ): RemoteViews {
    val rawDisplayText = resolveDisplayText(context, config, note)
    val fitted = fitTextToWidgetBounds(context, rawDisplayText, config, widgetOptions)
    val geometry = computePresetGeometry(config, widgetOptions)

    val layoutRes = layoutResFor(config.fontFamily, config.fontWeight)
    val textColor = config.effectiveTextColorArgb
    val gravity = gravityFor(config.textAlignment)

    val metrics = context.resources.displayMetrics
    val padHPx =
      TypedValue.applyDimension(
          TypedValue.COMPLEX_UNIT_DIP,
          geometry.paddingHorizontalDp.toFloat(),
          metrics,
        )
        .toInt()
    val padVPx =
      TypedValue.applyDimension(
          TypedValue.COMPLEX_UNIT_DIP,
          geometry.paddingVerticalDp.toFloat(),
          metrics,
        )
        .toInt()

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse("mandms://widget/$appWidgetId")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (note != null && !note.isProtected) {
          putExtra(EXTRA_OPEN_NOTE_ID, note.id)
        } else if (config.sourceMode == WidgetSourceMode.DAILY_AFFIRMATION) {
          putExtra(EXTRA_OPEN_AFFIRMATIONS, true)
        }
      }

    val pendingIntent =
      PendingIntent.getActivity(
        context,
        appWidgetId,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return RemoteViews(context.packageName, layoutRes).apply {
      when (config.appearanceMode) {
        WidgetAppearanceMode.NO_BACKGROUND -> {
          setInt(R.id.widget_root, "setBackgroundResource", 0)
          setInt(R.id.widget_root, "setBackgroundColor", Color.TRANSPARENT)
        }
        WidgetAppearanceMode.LIGHT -> {
          setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_light)
        }
        WidgetAppearanceMode.DARK -> {
          setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_dark)
        }
        WidgetAppearanceMode.AMOLED -> {
          setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_amoled)
        }
      }
      setInt(R.id.widget_text, "setBackgroundColor", Color.TRANSPARENT)
      setViewPadding(R.id.widget_root, padHPx, padVPx, padHPx, padVPx)
      setViewPadding(R.id.widget_text, 0, 0, 0, 0)
      setTextViewText(R.id.widget_text, fitted.text)
      setTextColor(R.id.widget_text, textColor)
      setTextViewTextSize(R.id.widget_text, TypedValue.COMPLEX_UNIT_SP, fitted.textSizeSp)
      setInt(R.id.widget_text, "setGravity", gravity)
      if (fitted.maxLines != null) {
        setInt(R.id.widget_text, "setMaxLines", fitted.maxLines)
      }
      setOnClickPendingIntent(R.id.widget_root, pendingIntent)
      setOnClickPendingIntent(R.id.widget_text, pendingIntent)
    }
  }

  suspend fun updateAllWidgets(context: Context) =
    withContext(Dispatchers.IO) {
      lastUpdateThread = Thread.currentThread()
      val appWidgetManager =
        runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return@withContext
      val componentName = ComponentName(context, AffirmationWidgetProvider::class.java)
      val appWidgetIds =
        runCatching { appWidgetManager.getAppWidgetIds(componentName) }.getOrNull()
          ?: return@withContext
      for (appWidgetId in appWidgetIds) {
        updateWidget(context, appWidgetManager, appWidgetId)
      }
    }
}
