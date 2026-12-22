package com.example.ui.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object HomeDateFormatter {

  fun effectiveActivityTimestamp(updatedAt: Long, createdAt: Long): Long =
    if (updatedAt > 0L) updatedAt else createdAt

  fun formatRelativeDate(
    updatedAt: Long,
    createdAt: Long,
    nowMs: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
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
