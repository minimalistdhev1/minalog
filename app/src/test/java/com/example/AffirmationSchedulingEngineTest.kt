package com.example

import com.example.data.local.NoteEntity
import com.example.data.preferences.AffirmationDayOfWeek
import com.example.data.preferences.AffirmationRotationMode
import com.example.data.preferences.AffirmationScheduleConfig
import com.example.data.preferences.AffirmationTimeSlot
import com.example.widget.AffirmationScheduleEngine
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AffirmationSchedulingEngineTest {

  private val utc = TimeZone.getTimeZone("UTC")

  private fun affirmation(
    id: Long,
    text: String = "Affirmation $id",
    enabled: Boolean = true,
    deletedAt: Long? = null,
    isProtected: Boolean = false,
  ): NoteEntity =
    NoteEntity(
      id = id,
      title = "",
      content = text,
      isDailyAffirmation = true,
      affirmationEnabled = enabled,
      deletedAt = deletedAt,
      isProtected = isProtected,
      createdAt = id * 1000L,
      updatedAt = id * 1000L,
    )

  private fun epochUtc(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int): Long {
    val cal = Calendar.getInstance(utc)
    cal.set(year, month1Based - 1, day, hour, minute, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  @Test
  fun dailyMode_holdsSelectionWithinDayAndAdvancesNextDay() {
    val pool = listOf(affirmation(1), affirmation(2), affirmation(3))
    val day1Morning = epochUtc(2026, 12, 22, 7, 0)
    val day1Evening = epochUtc(2026, 12, 22, 22, 30)
    val day2BeforeReset = epochUtc(2026, 12, 23, 5, 59)
    val day2AfterReset = epochUtc(2026, 12, 23, 6, 0)

    val initial =
      AffirmationScheduleConfig(
        rotationMode = AffirmationRotationMode.DAILY,
        dailyAffirmationId = 1L,
        dailyRotationHour = 6,
        dailyRotationMinute = 0,
      )

    val r1 = AffirmationScheduleEngine.evaluate(pool, initial, day1Morning, utc)
    assertEquals(1L, r1.activeAffirmation?.id)

    val r2 = AffirmationScheduleEngine.evaluate(pool, r1.updatedConfig, day1Evening, utc)
    assertEquals(1L, r2.activeAffirmation?.id)

    val r3 = AffirmationScheduleEngine.evaluate(pool, r2.updatedConfig, day2BeforeReset, utc)
    assertEquals(1L, r3.activeAffirmation?.id)

    val r4 = AffirmationScheduleEngine.evaluate(pool, r3.updatedConfig, day2AfterReset, utc)
    assertEquals(2L, r4.activeAffirmation?.id)
  }

  @Test
  fun scheduledMode_evaluatesTimeSlotsIncludingOvernightWrapAndDeduplicates() {
    val pool = listOf(affirmation(1), affirmation(2), affirmation(3))
    val slots =
      listOf(
        AffirmationTimeSlot("s1", hour = 12, minute = 0, affirmationId = 2L),
        AffirmationTimeSlot("s2", hour = 6, minute = 0, affirmationId = 1L),
        // Duplicate time should collapse cleanly in sanitizeAndSortSlots
        AffirmationTimeSlot("s3", hour = 6, minute = 0, affirmationId = 3L),
        AffirmationTimeSlot("s4", hour = 21, minute = 0, affirmationId = 3L),
      )
    val config =
      AffirmationScheduleConfig(
        rotationMode = AffirmationRotationMode.SCHEDULED,
        scheduledSlots = slots,
      )

    val sorted = AffirmationScheduleConfig.sanitizeAndSortSlots(slots)
    assertEquals(3, sorted.size)
    assertEquals(6, sorted[0].hour)
    assertEquals(12, sorted[1].hour)
    assertEquals(21, sorted[2].hour)

    val at0300 = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 22, 3, 0), utc)
    assertEquals(3L, at0300.activeAffirmation?.id) // Wrapped from 21:00 previous evening

    val at0900 = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 22, 9, 0), utc)
    assertEquals(sorted[0].affirmationId, at0900.activeAffirmation?.id)

    val at1400 = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 22, 14, 0), utc)
    assertEquals(2L, at1400.activeAffirmation?.id)

    val at2200 = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 22, 22, 0), utc)
    assertEquals(3L, at2200.activeAffirmation?.id)
  }

  @Test
  fun weeklyMode_mapsEachDayOfWeekCorrectly() {
    val pool = listOf(affirmation(1), affirmation(2), affirmation(3))
    val config =
      AffirmationScheduleConfig(
        rotationMode = AffirmationRotationMode.WEEKLY,
        weeklyAssignments =
          mapOf(
            AffirmationDayOfWeek.MONDAY.name to 1L,
            AffirmationDayOfWeek.TUESDAY.name to 2L,
            AffirmationDayOfWeek.WEDNESDAY.name to 3L,
          ),
      )

    // 2026-12-21 is Monday, 22 is Tuesday, 23 is Wednesday
    val mon = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 21, 10, 0), utc)
    val tue = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 22, 10, 0), utc)
    val wed = AffirmationScheduleEngine.evaluate(pool, config, epochUtc(2026, 12, 23, 10, 0), utc)

    assertEquals(1L, mon.activeAffirmation?.id)
    assertEquals(2L, tue.activeAffirmation?.id)
    assertEquals(3L, wed.activeAffirmation?.id)
  }

  @Test
  fun randomMode_respectsDurationAvoidsImmediateRepeatAndSkipsDisabledOrDeleted() {
    val pool =
      listOf(
        affirmation(1, enabled = true),
        affirmation(2, enabled = true),
        affirmation(3, enabled = false),
        affirmation(4, deletedAt = 12345L),
        affirmation(5, isProtected = true),
      )
    val start = epochUtc(2026, 12, 22, 10, 0)
    val config =
      AffirmationScheduleConfig(
        rotationMode = AffirmationRotationMode.RANDOM,
        displayDurationMinutes = 60,
        randomActiveAffirmationId = 1L,
        randomActiveUntilEpochMs = start + 60 * 60_000L,
      )

    // Still inside window: must stay on #1
    val inside =
      AffirmationScheduleEngine.evaluate(pool, config, start + 30 * 60_000L, utc, Random(42))
    assertEquals(1L, inside.activeAffirmation?.id)

    // After window: must pick #2 (the only other eligible item, skipping disabled/deleted/protected)
    val after =
      AffirmationScheduleEngine.evaluate(pool, config, start + 61 * 60_000L, utc, Random(42))
    assertEquals(2L, after.activeAffirmation?.id)
  }

  @Test
  fun shuffleNow_switchesActiveAffirmationAndSkipsDeletedPool() {
    val pool = listOf(affirmation(10), affirmation(20))
    val cfg = AffirmationScheduleConfig(activeAffirmationId = 10L, dailyAffirmationId = 10L)
    val res = AffirmationScheduleEngine.shuffleNow(pool, cfg, random = Random(7))
    assertNotNull(res)
    assertNotEquals(10L, res?.activeAffirmation?.id)
    assertEquals(20L, res?.activeAffirmation?.id)

    val emptyRes =
      AffirmationScheduleEngine.shuffleNow(listOf(affirmation(1, deletedAt = 999L)), cfg)
    assertNull(emptyRes)
  }

  @Test
  fun scheduleConfigJsonRoundTrip_preservesSlotsAndWeeklyAssignments() {
    val slots = listOf(AffirmationTimeSlot("a", 8, 15, 4L))
    val weekly = mapOf(AffirmationDayOfWeek.FRIDAY.name to 9L)
    val decodedSlots =
      AffirmationScheduleConfig.decodeSlots(AffirmationScheduleConfig.encodeSlots(slots))
    val decodedWeekly =
      AffirmationScheduleConfig.decodeWeeklyAssignments(
        AffirmationScheduleConfig.encodeWeeklyAssignments(weekly)
      )
    assertEquals(1, decodedSlots.size)
    assertEquals(8, decodedSlots[0].hour)
    assertEquals(15, decodedSlots[0].minute)
    assertEquals(4L, decodedSlots[0].affirmationId)
    assertEquals(9L, decodedWeekly[AffirmationDayOfWeek.FRIDAY.name])
  }
}
