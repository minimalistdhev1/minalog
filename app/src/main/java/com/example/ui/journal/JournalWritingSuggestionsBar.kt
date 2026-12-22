package com.example.ui.journal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Shared non-focus-stealing suggestion bar for spelling (red), grammar (blue), and style (amber)
 * feedback across Journal, Notes, and Affirmation editors.
 */
@Composable
fun JournalWritingSuggestionsBar(
  issue: WritingIssueSpan,
  onSelectSuggestion: (String) -> Unit,
  onIgnoreWord: ((String) -> Unit)?,
  onAddToDictionary: ((String) -> Unit)? = null,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
  val accentColor =
    when (issue.type) {
      WritingIssueType.SPELLING ->
        if (isDarkSurface) Color(0xFFFF6B6B) else Color(0xFFD32F2F)
      WritingIssueType.GRAMMAR ->
        if (isDarkSurface) Color(0xFF64B5F6) else Color(0xFF1976D2)
      WritingIssueType.STYLE ->
        if (isDarkSurface) Color(0xFFFFCA28) else Color(0xFFB7791F)
    }
  val label =
    when (issue.type) {
      WritingIssueType.SPELLING -> "Spelling"
      WritingIssueType.GRAMMAR -> "Grammar"
      WritingIssueType.STYLE -> "Style"
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    shape = MaterialTheme.shapes.small,
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .testTag("journal_writing_suggestions_bar"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "$label: \"${issue.originalText}\"",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!issue.reason.isNullOrBlank()) {
            Text(
              text = issue.reason,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("journal_suggestion_dismiss"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Dismiss suggestion",
            modifier = Modifier.size(18.dp),
          )
        }
      }

      if (issue.suggestions.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          issue.suggestions.forEachIndexed { idx, suggestion ->
            AssistChip(
              onClick = { onSelectSuggestion(suggestion) },
              label = { Text(suggestion, style = MaterialTheme.typography.labelLarge) },
              colors =
                AssistChipDefaults.assistChipColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
              modifier = Modifier.testTag("journal_suggestion_chip_$idx"),
            )
          }
        }
      } else {
        Text(
          text = "No automatic replacement suggested — your wording is kept as written.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 2.dp),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (issue.type == WritingIssueType.SPELLING && onAddToDictionary != null) {
          TextButton(
            onClick = { onAddToDictionary(issue.originalText) },
            modifier = Modifier.testTag("journal_suggestion_add_dictionary"),
          ) {
            Icon(
              imageVector = Icons.Rounded.BookmarkAdd,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add to dictionary", style = MaterialTheme.typography.labelMedium)
          }
        }
        if (onIgnoreWord != null) {
          TextButton(
            onClick = { onIgnoreWord(issue.originalText) },
            modifier = Modifier.testTag("journal_suggestion_ignore"),
          ) {
            Text("Ignore", style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }
}
