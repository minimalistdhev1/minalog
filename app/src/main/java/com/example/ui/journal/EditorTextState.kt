package com.example.ui.journal

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Authoritative local state holder for a single editor [BasicTextField] (`title` or `content`).
 *
 * Eliminates intermittent cursor jumps / resets during continuous typing by enforcing three invariants:
 * 1. **Synchronous latest value tracking**: Rapid multi-commit IME bursts within a single frame
 *    always see the exact preceding [TextFieldValue] (never a stale composed snapshot).
 * 2. **Stable document identity across autosave**: Assigning a Room ID to a brand-new note
 *    (`null -> newId`) adopts the new ID without recreating the state or resetting cursor selection.
 * 3. **Echo-safe external sync**: Asynchronous ViewModel state updates (`SAVING` -> `SAVED`, stale
 *    copies, focus flicker) never overwrite newer local text, active IME composition, or cursor
 *    position. Only genuine external changes while unfocused, initial loads, lock/unlock flips,
 *    or switches between distinct existing documents update the field.
 */
@Stable
class EditorTextFieldState(
  initialText: String = "",
  initialDocumentKey: Long? = null,
  initialLoaded: Boolean = false,
  initialUnlocked: Boolean = true,
) {
  private var currentDocumentKey: Long? = initialDocumentKey
  private var lastSyncedLoaded: Boolean = initialLoaded
  private var lastSyncedUnlocked: Boolean = initialUnlocked
  private var lastObservedExternalText: String = initialText
  private var lastEmittedText: String = initialText

  /**
   * Synchronously updated on every local edit (and external sync) so back-to-back IME callbacks
   * before recomposition always compare against the true latest text and selection.
   */
  var latestValue: TextFieldValue = TextFieldValue(text = initialText)
    private set

  /** Compose-observable field value passed directly to `BasicTextField`. */
  var value: TextFieldValue by mutableStateOf(TextFieldValue(text = initialText))
    private set

  /**
   * Applies an edit produced by the IME / user interaction.
   * Returns `true` if the underlying plain text changed and should be propagated to persistence.
   */
  fun applyLocalEdit(next: TextFieldValue): Boolean {
    val textChanged = next.text != latestValue.text
    latestValue = next
    value = next
    if (textChanged) {
      lastEmittedText = next.text
    }
    return textChanged
  }

  /**
   * Applies a deliberate in-place replacement (e.g., tapping a spelling/grammar suggestion chip).
   * Returns the updated text when the replacement matched and was applied, or `null` otherwise.
   */
  fun applySuggestionReplacement(
    start: Int,
    end: Int,
    expectedOriginal: String,
    replacement: String,
  ): String? {
    val current = latestValue.text
    if (start < 0 || end < start || end > current.length) return null
    if (current.substring(start, end) != expectedOriginal) return null
    val updated = current.replaceRange(start, end, replacement)
    val cursorPos = (start + replacement.length).coerceIn(0, updated.length)
    val next =
      TextFieldValue(
        text = updated,
        selection = TextRange(cursorPos),
        composition = null,
      )
    latestValue = next
    value = next
    lastEmittedText = updated
    return updated
  }

  /**
   * Reconciles external ViewModel/repository state without clobbering active typing, IME
   * composition, or deliberate cursor/selection placement.
   *
   * - `documentKey == null` represents an unsaved draft (new note). Transitioning `null -> newId`
   *   adopts the ID silently without touching [value] or cursor position.
   * - Switching between two distinct non-null document IDs (e.g., journal page 1 -> page 2)
   *   hydrates the new document cleanly.
   * - Losing unlock status immediately clears decrypted text from memory.
   */
  fun syncFromExternal(
    documentKey: Long?,
    isLoaded: Boolean,
    isUnlocked: Boolean,
    externalText: String,
    isFocused: Boolean,
  ) {
    // Immediate zero-trust wipe when locked
    if (!isUnlocked) {
      val wasUnlocked = lastSyncedUnlocked
      lastSyncedUnlocked = false
      lastSyncedLoaded = isLoaded
      currentDocumentKey = documentKey
      lastObservedExternalText = ""
      lastEmittedText = ""
      if (wasUnlocked || latestValue.text.isNotEmpty() || value.text.isNotEmpty()) {
        val cleared = TextFieldValue(text = "", selection = TextRange.Zero, composition = null)
        latestValue = cleared
        value = cleared
      }
      return
    }

    if (!isLoaded) {
      lastSyncedLoaded = false
      lastSyncedUnlocked = true
      currentDocumentKey = documentKey
      return
    }

    val justLoaded = !lastSyncedLoaded && isLoaded
    val justUnlocked = !lastSyncedUnlocked && isUnlocked
    val prevKey = currentDocumentKey
    val switchedExistingDocument =
      prevKey != null && documentKey != null && prevKey != documentKey

    lastSyncedLoaded = true
    lastSyncedUnlocked = true
    currentDocumentKey = documentKey

    // Brand-new note just received its persisted ID (null -> newId): NEVER reset text or cursor.
    if (prevKey == null && documentKey != null && !justLoaded && !justUnlocked) {
      lastObservedExternalText = externalText
      return
    }

    if (justLoaded || justUnlocked || switchedExistingDocument) {
      val hydrated =
        TextFieldValue(
          text = externalText,
          selection = TextRange.Zero,
          composition = null,
        )
      latestValue = hydrated
      value = hydrated
      lastObservedExternalText = externalText
      lastEmittedText = externalText
      return
    }

    // Same document: never overwrite active typing, composing text, or unacknowledged local edits.
    if (externalText == lastObservedExternalText) return
    if (externalText == lastEmittedText || externalText == latestValue.text) {
      lastObservedExternalText = externalText
      return
    }

    // Only accept a genuinely different external text update when unfocused and no newer local
    // edit is still waiting to round-trip through the ViewModel.
    if (!isFocused && lastObservedExternalText == lastEmittedText) {
      val clampedStart = latestValue.selection.start.coerceIn(0, externalText.length)
      val clampedEnd = latestValue.selection.end.coerceIn(0, externalText.length)
      val synced =
        TextFieldValue(
          text = externalText,
          selection = TextRange(clampedStart, clampedEnd),
          composition = null,
        )
      latestValue = synced
      value = synced
      lastObservedExternalText = externalText
      lastEmittedText = externalText
    }
  }
}
