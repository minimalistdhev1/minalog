package com.example.ui.components

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NoteEntity
import com.example.data.preferences.AffirmationDayOfWeek
import com.example.data.preferences.AffirmationRotationMode
import com.example.data.preferences.AffirmationScheduleConfig
import com.example.data.preferences.AffirmationTimeSlot
import com.example.widget.AffirmationScheduleEngine
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AffirmationSchedulePanel(
  config: AffirmationScheduleConfig,
  affirmations: List<NoteEntity>,
  activeAffirmationId: Long?,
  activeSubtitle: String,
  onUpdateConfig: (AffirmationScheduleConfig) -> Unit,
  onShuffleNow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val affById = remember(affirmations) { affirmations.associateBy { it.id } }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = modifier.fillMaxWidth().testTag("affirmation_schedule_panel"),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Display & Rotation",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = activeSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onShuffleNow,
          modifier = Modifier.testTag("schedule_shuffle_now_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Shuffle,
            contentDescription = "Shuffle active affirmation",
          )
        }
      }

      // Rotation mode selector (kept separate from Display Duration)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        AffirmationRotationMode.entries.forEach { mode ->
          FilterChip(
            selected = config.rotationMode == mode,
            onClick = { onUpdateConfig(config.copy(rotationMode = mode)) },
            label = { Text(mode.displayLabel) },
            modifier = Modifier.testTag("rotation_mode_${mode.name.lowercase()}"),
          )
        }
      }

      // Separate Display Duration control
      Text(
        text = "Display duration (interval)",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        AffirmationScheduleConfig.DURATION_PRESETS_MINUTES.forEach { mins ->
          FilterChip(
            selected = config.displayDurationMinutes == mins,
            onClick = { onUpdateConfig(config.copy(displayDurationMinutes = mins)) },
            label = { Text(AffirmationScheduleEngine.formatDurationLabel(mins)) },
            modifier = Modifier.testTag("display_duration_${mins}"),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      when (config.rotationMode) {
        AffirmationRotationMode.DAILY -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text =
                String.format(
                  java.util.Locale.ROOT,
                  "Daily rotation time: %02d:%02d",
                  config.dailyRotationHour,
                  config.dailyRotationMinute,
                ),
              style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
              onClick = {
                TimePickerDialog(
                  context,
                  { _, hour, minute ->
                    onUpdateConfig(
                      config.copy(dailyRotationHour = hour, dailyRotationMinute = minute)
                    )
                  },
                  config.dailyRotationHour,
                  config.dailyRotationMinute,
                  true,
                ).show()
              },
              modifier = Modifier.testTag("daily_rotation_time_button"),
            ) {
              Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Change")
            }
          }
        }

        AffirmationRotationMode.SCHEDULED -> {
          val sortedSlots =
            remember(config.scheduledSlots) {
              AffirmationScheduleConfig.sanitizeAndSortSlots(config.scheduledSlots)
            }
          if (sortedSlots.isEmpty()) {
            Text(
              text = "No time slots yet. Add slots like 06:00, 12:00, 16:00, or 21:00.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            sortedSlots.forEachIndexed { idx, slot ->
              val aff = affById[slot.affirmationId]
              val isActive = aff?.id == activeAffirmationId
              ScheduledSlotRow(
                slot = slot,
                affirmationLabel =
                  aff?.content?.ifBlank { aff.title } ?: "Deleted affirmation",
                isActive = isActive,
                canMoveUp = idx > 0,
                canMoveDown = idx < sortedSlots.lastIndex,
                affirmations = affirmations,
                onChangeTime = { hour, minute ->
                  val updated =
                    sortedSlots.map {
                      if (it.id == slot.id) it.copy(hour = hour, minute = minute) else it
                    }
                  onUpdateConfig(
                    config.copy(
                      scheduledSlots = AffirmationScheduleConfig.sanitizeAndSortSlots(updated)
                    )
                  )
                },
                onSelectAffirmation = { newId ->
                  val updated =
                    sortedSlots.map {
                      if (it.id == slot.id) it.copy(affirmationId = newId) else it
                    }
                  onUpdateConfig(config.copy(scheduledSlots = updated))
                },
                onMoveUp = {
                  if (idx > 0) {
                    val mutable = sortedSlots.toMutableList()
                    val prev = mutable[idx - 1]
                    mutable[idx - 1] = prev.copy(affirmationId = slot.affirmationId)
                    mutable[idx] = slot.copy(affirmationId = prev.affirmationId)
                    onUpdateConfig(config.copy(scheduledSlots = mutable))
                  }
                },
                onMoveDown = {
                  if (idx < sortedSlots.lastIndex) {
                    val mutable = sortedSlots.toMutableList()
                    val next = mutable[idx + 1]
                    mutable[idx + 1] = next.copy(affirmationId = slot.affirmationId)
                    mutable[idx] = slot.copy(affirmationId = next.affirmationId)
                    onUpdateConfig(config.copy(scheduledSlots = mutable))
                  }
                },
                onDelete = {
                  onUpdateConfig(
                    config.copy(scheduledSlots = sortedSlots.filterNot { it.id == slot.id })
                  )
                },
              )
            }
          }
          if (affirmations.isNotEmpty()) {
            Button(
              onClick = {
                val defaultTimes = listOf(6, 12, 16, 21)
                val usedHours = sortedSlots.map { it.hour }.toSet()
                val nextHour = defaultTimes.firstOrNull { it !in usedHours } ?: ((sortedSlots.size * 3 + 6) % 24)
                val candidateAff = affirmations[sortedSlots.size % affirmations.size]
                val newSlot =
                  AffirmationTimeSlot(
                    id = UUID.randomUUID().toString(),
                    hour = nextHour,
                    minute = 0,
                    affirmationId = candidateAff.id,
                  )
                onUpdateConfig(
                  config.copy(
                    scheduledSlots =
                      AffirmationScheduleConfig.sanitizeAndSortSlots(sortedSlots + newSlot)
                  )
                )
              },
              modifier = Modifier.testTag("add_scheduled_slot_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Add time slot")
            }
          }
        }

        AffirmationRotationMode.WEEKLY -> {
          AffirmationDayOfWeek.entries.forEach { day ->
            val assignedId = config.weeklyAssignments[day.name]
            val aff = assignedId?.let { affById[it] }
            var pickerOpen by remember(day.name) { mutableStateOf(false) }
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = day.shortLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(44.dp),
              )
              TextButton(
                onClick = { pickerOpen = true },
                modifier = Modifier.weight(1f).testTag("weekly_day_${day.name.lowercase()}"),
              ) {
                Text(
                  text = aff?.content?.ifBlank { aff.title } ?: "Not assigned (uses fallback)",
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
                DropdownMenuItem(
                  text = { Text("Clear assignment") },
                  onClick = {
                    pickerOpen = false
                    onUpdateConfig(
                      config.copy(weeklyAssignments = config.weeklyAssignments - day.name)
                    )
                  },
                )
                affirmations.forEach { item ->
                  DropdownMenuItem(
                    text = {
                      Text(
                        item.content.ifBlank { item.title },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    onClick = {
                      pickerOpen = false
                      onUpdateConfig(
                        config.copy(
                          weeklyAssignments = config.weeklyAssignments + (day.name to item.id)
                        )
                      )
                    },
                  )
                }
              }
            }
          }
        }

        AffirmationRotationMode.RANDOM -> {
          Text(
            text =
              "Rotates randomly every ${AffirmationScheduleEngine.formatDurationLabel(config.displayDurationMinutes)}, avoiding immediate repeats and skipping disabled or deleted affirmations.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ScheduledSlotRow(
  slot: AffirmationTimeSlot,
  affirmationLabel: String,
  isActive: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  affirmations: List<NoteEntity>,
  onChangeTime: (Int, Int) -> Unit,
  onSelectAffirmation: (Long) -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  val context = LocalContext.current
  var pickerExpanded by remember(slot.id) { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color =
      if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
      else MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth().testTag("scheduled_slot_${slot.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = {
          TimePickerDialog(
            context,
            { _, h, m -> onChangeTime(h, m) },
            slot.hour,
            slot.minute,
            true,
          ).show()
        },
      ) {
        Text(
          text = slot.formattedTime(),
          fontWeight = FontWeight.Bold,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        TextButton(onClick = { pickerExpanded = true }) {
          Text(
            text = affirmationLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        if (isActive) {
          Text(
            text = "Active now",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp),
          )
        }
        DropdownMenu(expanded = pickerExpanded, onDismissRequest = { pickerExpanded = false }) {
          affirmations.forEach { item ->
            DropdownMenuItem(
              text = {
                Text(
                  item.content.ifBlank { item.title },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              onClick = {
                pickerExpanded = false
                onSelectAffirmation(item.id)
              },
            )
          }
        }
      }
      if (canMoveUp) {
        IconButton(onClick = onMoveUp) {
          Icon(
            Icons.Filled.ArrowUpward,
            contentDescription = "Swap with earlier slot",
            modifier = Modifier.size(18.dp),
          )
        }
      }
      if (canMoveDown) {
        IconButton(onClick = onMoveDown) {
          Icon(
            Icons.Filled.ArrowDownward,
            contentDescription = "Swap with later slot",
            modifier = Modifier.size(18.dp),
          )
        }
      }
      IconButton(onClick = onDelete) {
        Icon(
          Icons.Filled.DeleteOutline,
          contentDescription = "Delete time slot",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
