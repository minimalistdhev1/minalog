package com.example.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun PatternLockPad(
  selectedNodes: List<Int>,
  onNodesChanged: (List<Int>) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  tagPrefix: String = "pattern",
  resetTrigger: Int = 0,
  onPatternCompleted: ((List<Int>) -> Unit)? = null,
  onPatternCancelled: (() -> Unit)? = null,
  showClearButton: Boolean = true,
) {
  val latestOnNodesChanged by rememberUpdatedState(onNodesChanged)
  val latestOnPatternCompleted by rememberUpdatedState(onPatternCompleted)
  val latestOnPatternCancelled by rememberUpdatedState(onPatternCancelled)

  val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
  val onPrimaryArgb = MaterialTheme.colorScheme.onPrimary.toArgb()
  val idleDotArgb = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
  val dotBorderArgb = MaterialTheme.colorScheme.outline.toArgb()

  var lastAppliedReset by remember { mutableIntStateOf(resetTrigger) }
  // Track the live view reference safely for the Clear button.
  val viewHolder = remember { arrayOfNulls<PatternLockView>(1) }

  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier =
        Modifier.widthIn(max = 224.dp)
          .fillMaxWidth()
          .aspectRatio(1f)
          .pointerInput(enabled) {
            awaitPointerEventScope {
              while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (enabled) {
                  event.changes.forEach { change ->
                    if (change.pressed && change.previousPressed) {
                      change.consume()
                    }
                  }
                }
              }
            }
          },
    ) {
      AndroidView(
        factory = { context ->
          PatternLockView(context).apply {
            setInputEnabled(enabled)
            setPalette(
              primary = primaryArgb,
              onPrimary = onPrimaryArgb,
              idleDot = idleDotArgb,
              dotBorder = dotBorderArgb,
            )
            onNodesChangedListener = { nodes -> latestOnNodesChanged(nodes) }
            onPatternCompletedListener = { nodes -> latestOnPatternCompleted?.invoke(nodes) }
            onPatternCancelledListener = { latestOnPatternCancelled?.invoke() }
            setSelectedNodesExternal(selectedNodes)
            viewHolder[0] = this
          }
        },
        update = { view ->
          viewHolder[0] = view
          view.setInputEnabled(enabled)
          view.setPalette(
            primary = primaryArgb,
            onPrimary = onPrimaryArgb,
            idleDot = idleDotArgb,
            dotBorder = dotBorderArgb,
          )
          view.onNodesChangedListener = { nodes -> latestOnNodesChanged(nodes) }
          view.onPatternCompletedListener = { nodes -> latestOnPatternCompleted?.invoke(nodes) }
          view.onPatternCancelledListener = { latestOnPatternCancelled?.invoke() }

          if (resetTrigger != lastAppliedReset) {
            lastAppliedReset = resetTrigger
            view.clearPattern()
          } else if (!view.isGestureActive()) {
            view.setSelectedNodesExternal(selectedNodes)
          }
          view.contentDescription =
            "3 by 3 pattern lock grid, ${selectedNodes.size} dots selected"
        },
        modifier =
          Modifier.fillMaxSize()
            .semantics {
              contentDescription = "3 by 3 pattern lock grid, ${selectedNodes.size} dots selected"
            }
            .testTag("${tagPrefix}_pad"),
      )
    }

    Spacer(modifier = Modifier.height(4.dp))
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text =
          if (selectedNodes.isEmpty()) "Drag across at least 4 dots"
          else "${selectedNodes.size} dots selected",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("${tagPrefix}_status"),
      )
      if (showClearButton) {
        TextButton(
          onClick = {
            viewHolder[0]?.clearPattern()
            latestOnNodesChanged(emptyList())
          },
          enabled = enabled && selectedNodes.isNotEmpty(),
          modifier = Modifier.testTag("${tagPrefix}_clear_button"),
        ) {
          Text("Clear")
        }
      }
    }
  }
}
