package com.finnuen.lemonary.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Generic helpers for the date/time strings sites put in list cards. Sites
 * write these in many shapes, so this is deliberately forgiving and returns
 * null instead of inventing a date it cannot read.
 */
object TimeText {
  private val dayFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)
  private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
  private val zone: ZoneId get() = ZoneId.systemDefault()

  private val relativeRegex = Regex(
    """(?i)\b(\d+)\s*(s|sec|secs|second|seconds|m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days|w|wk|week|weeks|mo|mos|month|months|y|yr|year|years)\s+ago\b""",
  )
  private val nowRegex = Regex("(?i)^(just now|now|today)$")
  private val trailingZRegex = Regex("Z$")
  private val millisRegex = Regex("""\.\d+""")
  private val dayFirstRegex = Regex("""^(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})(?:[ ,]+(\d{1,2}):(\d{2}))?""")
  private val atOnRegex = Regex("""(?i)\b(at|on)\b""")
  private val spaceRegex = Regex("""\s+""")
  private val namedDayFirstRegex = Regex("""^(\d{1,2})\s+([A-Za-z]{3,9})\s+(\d{4})(?:[ ]+(\d{1,2}):(\d{2}))?$""")
  private val namedMonthFirstRegex = Regex("""^([A-Za-z]{3,9})\s+(\d{1,2}),?\s+(\d{4})(?:[ ]+(\d{1,2}):(\d{2}))?$""")
  private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

  fun parseWhen(meta: String, now: Long = System.currentTimeMillis()): Long? {
    val text = meta.trim()
    if (text.isEmpty()) return null
    if (nowRegex.matches(text)) return now
    relativeRegex.find(text)?.let { m ->
      val amount = m.groupValues[1].toLongOrNull() ?: return@let
      val unit = m.groupValues[2].lowercase()
      val millis = when {
        unit.startsWith("s") -> 1_000L
        unit == "m" || unit.startsWith("min") -> 60_000L
        unit.startsWith("h") -> 3_600_000L
        unit.startsWith("d") -> 86_400_000L
        unit.startsWith("w") -> 7 * 86_400_000L
        unit.startsWith("mo") || unit.startsWith("month") -> 30 * 86_400_000L
        else -> 365 * 86_400_000L
      }
      return now - amount * millis
    }
    // Numeric epoch values occasionally appear as time text.
    text.toLongOrNull()?.let { n ->
      return when {
        n > 1_000_000_000_000L -> n
        n > 1_000_000_000L -> n * 1000L
        else -> null
      }
    }
    parseIso(text, now)?.let { return it }
    parseDayFirstOrMonthFirst(text)?.let { return it }
    parseNamedMonth(text)?.let { return it }
    return null
  }

  private fun parseIso(text: String, now: Long): Long? {
    val candidate = text.replace(' ', 'T').replace(trailingZRegex, "+00:00")
    return try {
      Instant.parse(candidate).toEpochMilli()
    } catch (_: DateTimeParseException) {
      try {
        val odt = java.time.OffsetDateTime.parse(candidate)
        odt.toInstant().toEpochMilli()
      } catch (_: Exception) {
        try {
          val local = LocalDateTime.parse(withoutMillis(candidate))
          local.atZone(zone).toInstant().toEpochMilli()
        } catch (_: Exception) {
          try {
            val date = LocalDate.parse(text.take(10))
            date.atStartOfDay(zone).toInstant().toEpochMilli()
          } catch (_: Exception) {
            null
          }
        }
      }
    }
  }

  private fun withoutMillis(value: String): String = value.replace(millisRegex, "")

  private fun parseDayFirstOrMonthFirst(text: String): Long? {
    val m = dayFirstRegex.find(text) ?: return null
    val a = m.groupValues[1].toIntOrNull() ?: return null
    val b = m.groupValues[2].toIntOrNull() ?: return null
    var year = m.groupValues[3].toIntOrNull() ?: return null
    if (year < 100) year += 2000
    val dayFirst = if (a > 12) true else if (b > 12) false else true
    val day = if (dayFirst) a else b
    val month = if (dayFirst) b else a
    return build(now = null, year = year, month = month, day = day, hour = m.groupValues[4].toIntOrNull() ?: 0, minute = m.groupValues[5].toIntOrNull() ?: 0)
  }

  private fun parseNamedMonth(text: String): Long? {
    val cleaned = text.replace(atOnRegex, " ").replace(',', ' ').replace(spaceRegex, " ").trim()
    val patterns = listOf(
      namedDayFirstRegex to true,
      namedMonthFirstRegex to false,
    )
    for ((regex, dayFirst) in patterns) {
      val m = regex.find(cleaned) ?: continue
      val monthText = if (dayFirst) m.groupValues[2] else m.groupValues[1]
      val day = (if (dayFirst) m.groupValues[1] else m.groupValues[2]).toIntOrNull() ?: continue
      val year = m.groupValues[3].toIntOrNull() ?: continue
      val month = monthNumber(monthText) ?: continue
      return build(null, year, month, day, m.groupValues[4].toIntOrNull() ?: 0, m.groupValues[5].toIntOrNull() ?: 0)
    }
    return null
  }

  private fun monthNumber(text: String): Int? {
    val prefix = text.lowercase(Locale.ROOT).take(3)
    val index = months.indexOf(prefix)
    return if (index >= 0) index + 1 else null
  }

  private fun build(now: Long?, year: Int, month: Int, day: Int, hour: Int, minute: Int): Long? = try {
    LocalDateTime.of(LocalDate.of(year, month, day), LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
      .atZone(zone)
      .toInstant()
      .toEpochMilli()
  } catch (_: Exception) {
    null
  }

  fun dayKey(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

  fun dayHeader(millis: Long): String = dayKey(millis).format(dayFormat)

  fun clock(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(timeFormat)

  fun relative(millis: Long, now: Long = System.currentTimeMillis()): String {
    val diff = (now - millis).coerceAtLeast(0)
    val minutes = diff / 60_000
    val hours = diff / 3_600_000
    val days = diff / 86_400_000
    return when {
      minutes < 1 -> "just now"
      minutes == 1L -> "1 minute ago"
      minutes < 60 -> "$minutes minutes ago"
      hours == 1L -> "1 hour ago"
      hours < 24 -> "$hours hours ago"
      days == 1L -> "1 day ago"
      days < 7 -> "$days days ago"
      else -> dayHeader(millis)
    }
  }

  fun relativeShort(millis: Long, now: Long = System.currentTimeMillis()): String {
    val diff = (now - millis).coerceAtLeast(0)
    val minutes = diff / 60_000
    val hours = diff / 3_600_000
    val days = diff / 86_400_000
    return when {
      minutes < 1 -> "now"
      minutes < 60 -> "${minutes}m"
      hours < 24 -> "${hours}h"
      days < 14 -> "${days}d"
      else -> dayHeader(millis)
    }
  }
}
