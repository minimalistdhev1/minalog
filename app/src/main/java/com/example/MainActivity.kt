package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.ThemeMode
import com.example.ui.MandMsApp
import com.example.ui.theme.MandMsTheme
import com.example.widget.AffirmationWidgetUpdater

data class WidgetLaunchTarget(
  val noteId: Long = -1L,
  val openAffirmations: Boolean = false,
  val token: Long = 0L,
)

class MainActivity : FragmentActivity() {

  private var widgetLaunchTarget by mutableStateOf(WidgetLaunchTarget())

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val container = (application as MandMsApplication).container
    applyWindowTheme(container.themeManager.themeMode.value)
    handleWidgetIntent(intent)

    setContent {
      val themeMode by container.themeManager.themeMode.collectAsStateWithLifecycle()
      val appFontFamily by container.themeManager.appFontFamily.collectAsStateWithLifecycle()
      val appFontWeight by container.themeManager.appFontWeight.collectAsStateWithLifecycle()
      val appAccentPreset by container.themeManager.appAccentPreset.collectAsStateWithLifecycle()
      val appAccentCustomColorArgb by
        container.themeManager.appAccentCustomColorArgb.collectAsStateWithLifecycle()
      val notebookRimEnabled by
        container.themeManager.notebookRimEnabled.collectAsStateWithLifecycle()
      val notebookBindingConfig by
        container.themeManager.notebookBindingConfig.collectAsStateWithLifecycle()
      val windowSecureRequired by
        container.securityManager.windowSecureRequired.collectAsStateWithLifecycle()

      LaunchedEffect(themeMode) { applyWindowTheme(themeMode) }

      LaunchedEffect(windowSecureRequired) {
        if (windowSecureRequired) {
          window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      MandMsTheme(
        themeMode = themeMode,
        appFontFamily = appFontFamily,
        appFontWeight = appFontWeight,
        accentPreset = appAccentPreset,
        customAccentColorArgb = appAccentCustomColorArgb,
        notebookRimEnabled = notebookRimEnabled,
        notebookBindingConfig = notebookBindingConfig,
      ) {
        MandMsApp(
          container = container,
          widgetLaunchTarget = widgetLaunchTarget,
          onWidgetTargetConsumed = { widgetLaunchTarget = WidgetLaunchTarget() },
        )
      }
    }
  }

  override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) {
      (application as? MandMsApplication)?.container?.securityManager?.lockAll()
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleWidgetIntent(intent)
  }

  private fun handleWidgetIntent(intent: Intent?) {
    if (intent == null) return
    val noteId = intent.getLongExtra(AffirmationWidgetUpdater.EXTRA_OPEN_NOTE_ID, -1L)
    val openAffirmations =
      intent.getBooleanExtra(AffirmationWidgetUpdater.EXTRA_OPEN_AFFIRMATIONS, false)
    if (noteId > 0L || openAffirmations) {
      widgetLaunchTarget =
        WidgetLaunchTarget(
          noteId = noteId,
          openAffirmations = openAffirmations,
          token = System.nanoTime(),
        )
    }
  }

  private fun applyWindowTheme(themeMode: ThemeMode) {
    val systemIsDark =
      (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    val effectiveMode =
      if (themeMode == ThemeMode.FOLLOW_SYSTEM) {
        if (systemIsDark) ThemeMode.DARK else ThemeMode.LIGHT
      } else {
        themeMode
      }
    when (effectiveMode) {
      ThemeMode.LIGHT, ThemeMode.FOLLOW_SYSTEM -> {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.WHITE))
        enableEdgeToEdge(
          statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
          navigationBarStyle =
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
      }
      ThemeMode.PAPER_WHITE -> {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.parseColor("#F8F4EC")))
        enableEdgeToEdge(
          statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
          navigationBarStyle =
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
      }
      ThemeMode.DARK -> {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.parseColor("#181A1D")))
        enableEdgeToEdge(
          statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
          navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
      }
      ThemeMode.BLACK -> {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
        enableEdgeToEdge(
          statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
          navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
      }
      ThemeMode.TRANSPARENT -> {
        // Wallpaper-based Transparent theme renders inside the app window (no live windowShowWallpaper).
        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.parseColor("#13181E")))
        enableEdgeToEdge(
          statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
          navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
      }
    }
  }
}
