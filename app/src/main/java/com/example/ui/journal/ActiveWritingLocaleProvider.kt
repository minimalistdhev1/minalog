package com.example.ui.journal

import android.content.Context
import android.os.Build
import android.view.inputmethod.InputMethodManager
import androidx.core.os.ConfigurationCompat
import java.util.Locale

interface WritingLocaleProvider {
  fun activeLocale(): Locale
}

class AndroidWritingLocaleProvider(context: Context) : WritingLocaleProvider {
  private val appContext = context.applicationContext

  override fun activeLocale(): Locale {
    val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    val subtype = runCatching { imm?.currentInputMethodSubtype }.getOrNull()
    if (subtype != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        val tag = runCatching { subtype.languageTag }.getOrNull()
        if (!tag.isNullOrBlank()) {
          val parsed = Locale.forLanguageTag(tag)
          if (parsed.language.isNotBlank()) return parsed
        }
      }
      @Suppress("DEPRECATION")
      val rawLocale = runCatching { subtype.locale }.getOrNull()
      if (!rawLocale.isNullOrBlank()) {
        val normalized = rawLocale.replace('_', '-')
        val parsed = Locale.forLanguageTag(normalized)
        if (parsed.language.isNotBlank()) return parsed
      }
    }

    val configLocale = ConfigurationCompat.getLocales(appContext.resources.configuration).get(0)
    if (configLocale != null && configLocale.language.isNotBlank()) {
      return configLocale
    }

    return Locale.getDefault()
  }
}
