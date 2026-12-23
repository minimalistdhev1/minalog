package com.example.data.preferences

import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

enum class AffirmationRotationMode(val displayLabel: String) {
  DAILY("Daily"),
  SCHEDULED("Scheduled"),
  WEEKLY("Weekly"),
  RANDOM("Random");

  companion object {
    fun fromStoredName(raw: String?): AffirmationRotationMode {
      return entries.firstOrNull { it.name == raw } ?: DAILY
    }
  }
}

enum class AffirmationDayOfWeek(
  val calendarDay: Int,
  val shortLabel: String,
  val fullLabel: String,
) {
  MONDAY(Calendar.MONDAY, "Mon", "Monday"),
  TUESDAY(Calendar.TUESDAY, "Tue", "Tuesday"),
  WEDNESDAY(Calendar.WEDNESDAY, "Wed", "Wednesday"),
  THURSDAY(Calendar.THURSDAY, "Thu", "Thursday"),
  FRIDAY(Calendar.FRIDAY, "Fri", "Friday"),
  SATURDAY(Calendar.SATURDAY, "Sat", "Saturday"),
  SUNDAY(Calendar.SUNDAY, "Sun", "Sunday");

  companion object {
    fun fromCalendarDay(day: Int): AffirmationDayOfWeek {
      return entries.firstOrNull { it.calendarDay == day } ?: MONDAY
    }
  }
}

data class AffirmationTimeSlot(
  val id: String,
  val hour: Int,
  val minute: Int,
  val affirmationId: Long,
) {
  val minutesOfDay: Int
    get() = (hour.coerceIn(0, 23) * 60) + minute.coerceIn(0, 59)

  fun formattedTime(): String {
    val h = hour.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    return String.format(java.util.Locale.ROOT, "%02d:%02d", h, m)
  }
}

data class AffirmationScheduleConfig(
  val rotationMode: AffirmationRotationMode = AffirmationRotationMode.DAILY,
  /** Separate Display Duration in minutes (used for RANDOM interval and display reminders). */
  val displayDurationMinutes: Int = DEFAULT_DURATION_MINUTES,
  /** Selected affirmation for DAILY mode (or manual override). */
  val dailyAffirmationId: Long? = null,
  /** Daily reset hour/minute (local time) for DAILY rotation. */
  val dailyRotationHour: Int = 6,
  val dailyRotationMinute: Int = 0,
  /** Ordered time slots for SCHEDULED mode. */
  val scheduledSlots: List<AffirmationTimeSlot> = emptyList(),
  /** Map of AffirmationDayOfWeek name -> affirmation note ID for WEEKLY mode. */
  val weeklyAssignments: Map<String, Long> = emptyMap(),
  /** Random rotation state (persisted so app & widgets always match). */
  val randomActiveAffirmationId: Long? = null,
  val randomLastAffirmationId: Long? = null,
  val randomActiveUntilEpochMs: Long = 0L,
  /** Tracks last evaluated local day key (yyyyMMdd) for daily rollover. */
  val lastEvaluatedDayKey: Int = 0,
  /** Persisted resolved active affirmation ID shared across app & widgets. */
  val activeAffirmationId: Long? = null,
  /** Whether the Home screen Daily Affirmation card is collapsed. */
  val headerCollapsed: Boolean = false,
  /** Optional cover artwork path dedicated to the affirmation card (does not force app theme). */
  val headerCoverPath: String? = null,
  /** Optional custom text color override for the affirmation card cover. */
  val headerTextColorArgb: Int? = null,
) {
  companion object {
    const val DEFAULT_DURATION_MINUTES = 1440 // 24 hours
    val DURATION_PRESETS_MINUTES = listOf(15, 30, 60, 120, 240, 360, 720, 1440)

    fun encodeSlots(slots: List<AffirmationTimeSlot>): String {
      val arr = JSONArray()
      slots.forEach { slot ->
        arr.put(
          JSONObject().apply {
            put("id", slot.id)
            put("hour", slot.hour.coerceIn(0, 23))
            put("minute", slot.minute.coerceIn(0, 59))
            put("affirmationId", slot.affirmationId)
          }
        )
      }
      return arr.toString()
    }

    fun decodeSlots(raw: String?): List<AffirmationTimeSlot> {
      if (raw.isNullOrBlank()) return emptyList()
      return runCatching {
          val arr = JSONArray(raw)
          buildList {
            for (i in 0 until arr.length()) {
              val obj = arr.getJSONObject(i)
              val id = obj.optString("id", "").ifBlank { "slot_$i" }
              val hour = obj.optInt("hour", 8).coerceIn(0, 23)
              val minute = obj.optInt("minute", 0).coerceIn(0, 59)
              val affId = obj.optLong("affirmationId", -1L)
              if (affId > 0L) {
                add(AffirmationTimeSlot(id = id, hour = hour, minute = minute, affirmationId = affId))
              }
            }
          }
        }
        .getOrDefault(emptyList())
    }

    fun encodeWeeklyAssignments(assignments: Map<String, Long>): String {
      val obj = JSONObject()
      assignments.forEach { (dayKey, affId) ->
        if (affId > 0L) obj.put(dayKey, affId)
      }
      return obj.toString()
    }

    fun decodeWeeklyAssignments(raw: String?): Map<String, Long> {
      if (raw.isNullOrBlank()) return emptyMap()
      return runCatching {
          val obj = JSONObject(raw)
          buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
              val k = keys.next()
              val id = obj.optLong(k, -1L)
              if (id > 0L) put(k, id)
            }
          }
        }
        .getOrDefault(emptyMap())
    }

    /** Prevents duplicate time slots at the same hour:minute. */
    fun sanitizeAndSortSlots(slots: List<AffirmationTimeSlot>): List<AffirmationTimeSlot> {
      val seenTimes = mutableSetOf<Int>()
      return slots
        .sortedBy { it.minutesOfDay }
        .filter { slot -> seenTimes.add(slot.minutesOfDay) }
    }
  }
}
