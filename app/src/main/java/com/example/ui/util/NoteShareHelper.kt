package com.example.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.example.R

sealed interface ShareResult {
  data object Success : ShareResult

  data object EmptyNote : ShareResult

  data object NoShareAppAvailable : ShareResult
}

object NoteShareHelper {

  fun formatPlainText(title: String, content: String): String {
    val cleanTitle = title.trim()
    val cleanContent = content.trim()
    return buildString {
      if (cleanTitle.isNotEmpty()) {
        append(cleanTitle)
      }
      if (cleanContent.isNotEmpty()) {
        if (isNotEmpty()) append("\n\n")
        append(cleanContent)
      }
    }
  }

  fun buildShareIntent(
    title: String,
    content: String,
    defaultSubject: String = "Minalog Note",
  ): Intent {
    val plainText = formatPlainText(title, content)
    return Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, title.trim().ifBlank { defaultSubject })
      putExtra(Intent.EXTRA_TEXT, plainText)
    }
  }

  fun shareNote(context: Context, title: String, content: String): ShareResult {
    val formatted = formatPlainText(title, content)
    if (formatted.isBlank()) {
      return ShareResult.EmptyNote
    }

    val sendIntent =
      buildShareIntent(
        title = title,
        content = content,
        defaultSubject = context.getString(R.string.note_share_default_subject),
      )
    val canResolve =
      runCatching { sendIntent.resolveActivity(context.packageManager) != null }.getOrDefault(false)
    if (!canResolve) {
      return ShareResult.NoShareAppAvailable
    }

    val chooser =
      Intent.createChooser(sendIntent, "Share note").apply {
        if (context !is android.app.Activity) {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
    return try {
      context.startActivity(chooser)
      ShareResult.Success
    } catch (_: ActivityNotFoundException) {
      ShareResult.NoShareAppAvailable
    } catch (_: SecurityException) {
      ShareResult.NoShareAppAvailable
    }
  }
}
