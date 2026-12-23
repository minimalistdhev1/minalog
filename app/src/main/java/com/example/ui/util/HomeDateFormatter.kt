package com.example.ui.util

import android.os.Build
import androidx.annotation.RequiresApi
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object HomeDateFormatter {

  fun effectiveActivityTimestamp(updatedAt: Long, createdAt: Long): Long =
    if (updatedAt > 0L) updatedAt else createdAt

  fun formatRelativeDate(
    updatedAt: Long,
    createdAt: Long,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault(),
  ): String {
    val effectiveMs = effectiveActivityTimestamp(updatedAt, createdAt).coerceAtLeast(0L)
    val itemCal = Calendar.getInstance(timeZone, locale).apply { timeInMillis = effectiveMs }
    val todayCal = Calendar.getInstance(timeZone, locale).apply { timeInMillis = nowMs }
    val yesterdayCal =
      Calendar.getInstance(timeZone, locale).apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -1)
      }

    val sameYear = itemCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR)
    val isToday = sameYear && itemCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
    val isYesterday =
      itemCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
        itemCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)

    return when {
      isToday -> "Today"
      isYesterday -> "Yesterday"
      sameYear ->
        SimpleDateFormat("d MMMM", locale).apply { this.timeZone = timeZone }.format(Date(effectiveMs))
      else ->
        SimpleDateFormat("d MMM yyyy", locale).apply { this.timeZone = timeZone }.format(Date(effectiveMs))
    }
  }

  @RequiresApi(Build.VERSION_CODES.O)
  fun formatRelativeDate(
    updatedAt: Long,
    createdAt: Long,
    nowMs: Long = System.currentTimeMillis(),
    zoneId: ZoneId,
    locale: Locale = Locale.getDefault(),
  ): String {
    val effectiveMs = effectiveActivityTimestamp(updatedAt, createdAt).coerceAtLeast(0L)
    val itemDate = Instant.ofEpochMilli(effectiveMs).atZone(zoneId).toLocalDate()
    val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()

    return when {
      itemDate == today -> "Today"
      itemDate == today.minusDays(1) -> "Yesterday"
      itemDate.year == today.year ->
        itemDate.format(DateTimeFormatter.ofPattern("d MMMM", locale))
      else -> itemDate.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    }
  }
}
