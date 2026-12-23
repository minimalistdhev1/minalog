package com.example.widget

import com.example.data.local.NoteEntity
import com.example.data.preferences.AffirmationDayOfWeek
import com.example.data.preferences.AffirmationRotationMode
import com.example.data.preferences.AffirmationScheduleConfig
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

data class AffirmationEvaluationResult(
  val activeAffirmation: NoteEntity?,
  val subtitle: String,
  val nextTransitionEpochMs: Long,
  val updatedConfig: AffirmationScheduleConfig,
)

/**
 * Single shared affirmation scheduling engine used by BOTH the main app and home-screen widgets.
 * Pure Kotlin (API 21+) so it is fast, timezone-aware, and thoroughly testable on JVM/Robolectric.
 */
object AffirmationScheduleEngine {

  fun evaluate(
    affirmations: List<NoteEntity>,
    config: AffirmationScheduleConfig,
    nowEpochMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    random: Random = Random.Default,
  ): AffirmationEvaluationResult {
    // Only non-deleted, non-protected, enabled affirmations participate in rotation.
    val pool =
      affirmations.filter {
        it.deletedAt == null && !it.isProtected && it.isDailyAffirmation && it.affirmationEnabled
      }
    val fallbackPool =
      if (pool.isNotEmpty()) pool
      else affirmations.filter { it.deletedAt == null && !it.isProtected && it.isDailyAffirmation }

    if (fallbackPool.isEmpty()) {
      return AffirmationEvaluationResult(
        activeAffirmation = null,
        subtitle = "No active affirmations",
        nextTransitionEpochMs = computeNextDayBoundary(nowEpochMs, 6, 0, timeZone),
        updatedConfig = config.copy(activeAffirmationId = null),
      )
    }

    val byId = fallbackPool.associateBy { it.id }

    return when (config.rotationMode) {
      AffirmationRotationMode.DAILY -> evaluateDaily(fallbackPool, byId, config, nowEpochMs, timeZone)
      AffirmationRotationMode.SCHEDULED ->
        evaluateScheduled(fallbackPool, byId, config, nowEpochMs, timeZone)
      AffirmationRotationMode.WEEKLY -> evaluateWeekly(fallbackPool, byId, config, nowEpochMs, timeZone)
      AffirmationRotationMode.RANDOM -> evaluateRandom(fallbackPool, byId, config, nowEpochMs, random)
    }
  }

  private fun evaluateDaily(
    pool: List<NoteEntity>,
    byId: Map<Long, NoteEntity>,
    config: AffirmationScheduleConfig,
    nowEpochMs: Long,
    timeZone: TimeZone,
  ): AffirmationEvaluationResult {
    val currentDayKey = computeEffectiveDayKey(nowEpochMs, config.dailyRotationHour, config.dailyRotationMinute, timeZone)
    val nextTransition =
      computeNextDayBoundary(nowEpochMs, config.dailyRotationHour, config.dailyRotationMinute, timeZone)

    val selected: NoteEntity =
      (if (config.lastEvaluatedDayKey == currentDayKey && config.dailyAffirmationId != null) {
        byId[config.dailyAffirmationId]
      } else if (config.lastEvaluatedDayKey == 0 && config.dailyAffirmationId != null) {
        byId[config.dailyAffirmationId]
      } else if (config.lastEvaluatedDayKey != currentDayKey && config.dailyAffirmationId != null && pool.size > 1) {
        // Advance deterministically on daily rollover to next affirmation
        val sortedIds = pool.map { it.id }.sorted()
        val prevIdx = sortedIds.indexOf(config.dailyAffirmationId)
        val nextId = if (prevIdx >= 0) sortedIds[(prevIdx + 1) % sortedIds.size] else sortedIds.first()
        byId[nextId]
      } else {
        byId[config.dailyAffirmationId]
      }) ?: pool.first()

    val timeText = String.format(java.util.Locale.ROOT, "%02d:%02d", config.dailyRotationHour, config.dailyRotationMinute)
    return AffirmationEvaluationResult(
      activeAffirmation = selected,
      subtitle = "Your daily reminder · $timeText",
      nextTransitionEpochMs = nextTransition,
      updatedConfig =
        config.copy(
          dailyAffirmationId = selected.id,
          activeAffirmationId = selected.id,
          lastEvaluatedDayKey = currentDayKey,
        ),
    )
  }

  private fun evaluateScheduled(
    pool: List<NoteEntity>,
    byId: Map<Long, NoteEntity>,
    config: AffirmationScheduleConfig,
    nowEpochMs: Long,
    timeZone: TimeZone,
  ): AffirmationEvaluationResult {
    val slots = AffirmationScheduleConfig.sanitizeAndSortSlots(config.scheduledSlots)
    val validSlots = slots.filter { byId.containsKey(it.affirmationId) }
    if (validSlots.isEmpty()) {
      val fallback = config.activeAffirmationId?.let { byId[it] } ?: pool.first()
      return AffirmationEvaluationResult(
        activeAffirmation = fallback,
        subtitle = "Scheduled · No active time slots",
        nextTransitionEpochMs = computeNextDayBoundary(nowEpochMs, 0, 0, timeZone),
        updatedConfig = config.copy(activeAffirmationId = fallback.id),
      )
    }

    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowEpochMs }
    val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

    // Pick the latest slot whose start time <= nowMinutes; if before the first slot of the day,
    // wrap around to the LAST slot from yesterday (overnight/midnight boundary handling!).
    val activeSlot =
      validSlots.lastOrNull { it.minutesOfDay <= nowMinutes } ?: validSlots.last()
    val nextSlot =
      validSlots.firstOrNull { it.minutesOfDay > nowMinutes } ?: validSlots.first()
    val nextSlotTomorrow = nextSlot.minutesOfDay <= nowMinutes

    val nextTransition =
      Calendar.getInstance(timeZone)
        .apply {
          timeInMillis = nowEpochMs
          if (nextSlotTomorrow) add(Calendar.DAY_OF_YEAR, 1)
          set(Calendar.HOUR_OF_DAY, nextSlot.hour)
          set(Calendar.MINUTE, nextSlot.minute)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }
        .timeInMillis

    val activeNote = byId[activeSlot.affirmationId] ?: pool.first()
    return AffirmationEvaluationResult(
      activeAffirmation = activeNote,
      subtitle = "Scheduled · ${activeSlot.formattedTime()} (next ${nextSlot.formattedTime()})",
      nextTransitionEpochMs = nextTransition,
      updatedConfig = config.copy(activeAffirmationId = activeNote.id),
    )
  }

  private fun evaluateWeekly(
    pool: List<NoteEntity>,
    byId: Map<Long, NoteEntity>,
    config: AffirmationScheduleConfig,
    nowEpochMs: Long,
    timeZone: TimeZone,
  ): AffirmationEvaluationResult {
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowEpochMs }
    val dayOfWeek = AffirmationDayOfWeek.fromCalendarDay(cal.get(Calendar.DAY_OF_WEEK))
    val assignedId = config.weeklyAssignments[dayOfWeek.name]
    val activeNote =
      assignedId?.let { byId[it] }
        ?: config.activeAffirmationId?.let { byId[it] }
        ?: pool.first()

    val nextTransition = computeNextDayBoundary(nowEpochMs, 0, 0, timeZone)
    return AffirmationEvaluationResult(
      activeAffirmation = activeNote,
      subtitle = "Weekly · ${dayOfWeek.fullLabel}",
      nextTransitionEpochMs = nextTransition,
      updatedConfig = config.copy(activeAffirmationId = activeNote.id),
    )
  }

  private fun evaluateRandom(
    pool: List<NoteEntity>,
    byId: Map<Long, NoteEntity>,
    config: AffirmationScheduleConfig,
    nowEpochMs: Long,
    random: Random,
  ): AffirmationEvaluationResult {
    val durationMs = (config.displayDurationMinutes.coerceAtLeast(1) * 60_000L)
    val currentActive = config.randomActiveAffirmationId?.let { byId[it] }
    val stillValid = currentActive != null && config.randomActiveUntilEpochMs > nowEpochMs

    if (stillValid && currentActive != null) {
      return AffirmationEvaluationResult(
        activeAffirmation = currentActive,
        subtitle = "Random · ${formatDurationLabel(config.displayDurationMinutes)}",
        nextTransitionEpochMs = config.randomActiveUntilEpochMs,
        updatedConfig = config.copy(activeAffirmationId = currentActive.id),
      )
    }

    val picked = pickRandomAvoidingRepeat(pool, config.randomActiveAffirmationId ?: config.randomLastAffirmationId, random)
    val nextUntil = nowEpochMs + durationMs
    return AffirmationEvaluationResult(
      activeAffirmation = picked,
      subtitle = "Random · ${formatDurationLabel(config.displayDurationMinutes)}",
      nextTransitionEpochMs = nextUntil,
      updatedConfig =
        config.copy(
          randomLastAffirmationId = config.randomActiveAffirmationId,
          randomActiveAffirmationId = picked.id,
          randomActiveUntilEpochMs = nextUntil,
          activeAffirmationId = picked.id,
        ),
    )
  }

  fun shuffleNow(
    affirmations: List<NoteEntity>,
    config: AffirmationScheduleConfig,
    nowEpochMs: Long = System.currentTimeMillis(),
    random: Random = Random.Default,
  ): AffirmationEvaluationResult? {
    val pool =
      affirmations.filter {
        it.deletedAt == null && !it.isProtected && it.isDailyAffirmation && it.affirmationEnabled
      }
    val fallbackPool =
      if (pool.isNotEmpty()) pool
      else affirmations.filter { it.deletedAt == null && !it.isProtected && it.isDailyAffirmation }
    if (fallbackPool.isEmpty()) return null

    val currentId = config.activeAffirmationId ?: config.dailyAffirmationId ?: config.randomActiveAffirmationId
    val picked = pickRandomAvoidingRepeat(fallbackPool, currentId, random)
    val durationMs = config.displayDurationMinutes.coerceAtLeast(1) * 60_000L
    val nextUntil = nowEpochMs + durationMs
    val updated =
      config.copy(
        dailyAffirmationId =
          if (config.rotationMode == AffirmationRotationMode.DAILY) picked.id else config.dailyAffirmationId,
        randomLastAffirmationId = currentId,
        randomActiveAffirmationId = picked.id,
        randomActiveUntilEpochMs = nextUntil,
        activeAffirmationId = picked.id,
      )
    val subtitle =
      when (config.rotationMode) {
        AffirmationRotationMode.DAILY -> "Daily · Shuffled"
        AffirmationRotationMode.SCHEDULED -> "Scheduled · Shuffled"
        AffirmationRotationMode.WEEKLY -> "Weekly · Shuffled"
        AffirmationRotationMode.RANDOM -> "Random · ${formatDurationLabel(config.displayDurationMinutes)}"
      }
    return AffirmationEvaluationResult(
      activeAffirmation = picked,
      subtitle = subtitle,
      nextTransitionEpochMs = nextUntil,
      updatedConfig = updated,
    )
  }

  private fun pickRandomAvoidingRepeat(
    pool: List<NoteEntity>,
    excludeId: Long?,
    random: Random,
  ): NoteEntity {
    if (pool.size <= 1) return pool.first()
    val candidates = pool.filter { it.id != excludeId }
    val target = if (candidates.isNotEmpty()) candidates else pool
    return target[random.nextInt(target.size)]
  }

  fun computeEffectiveDayKey(
    epochMs: Long,
    resetHour: Int,
    resetMinute: Int,
    timeZone: TimeZone,
  ): Int {
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
    val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val resetMinutes = resetHour.coerceIn(0, 23) * 60 + resetMinute.coerceIn(0, 59)
    if (nowMinutes < resetMinutes) {
      cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return cal.get(Calendar.YEAR) * 10_000 +
      (cal.get(Calendar.MONTH) + 1) * 100 +
      cal.get(Calendar.DAY_OF_MONTH)
  }

  fun computeNextDayBoundary(
    nowEpochMs: Long,
    hour: Int,
    minute: Int,
    timeZone: TimeZone,
  ): Long {
    val cal =
      Calendar.getInstance(timeZone).apply {
        timeInMillis = nowEpochMs
        set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    if (cal.timeInMillis <= nowEpochMs) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis
  }

  fun formatDurationLabel(minutes: Int): String {
    return when {
      minutes >= 1440 && minutes % 1440 == 0 -> "${minutes / 1440}d"
      minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
      else -> "${minutes}m"
    }
  }
}
