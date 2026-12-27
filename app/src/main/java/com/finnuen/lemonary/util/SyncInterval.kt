package com.finnuen.lemonary.util

/** Formats and validates the background sync interval shown as DD:HH. */
object SyncInterval {
  const val MIN_MINUTES = 60
  const val DEFAULT_MINUTES = 12 * 60
  const val MAX_DAYS = 99

  fun format(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val days = safe / 1440
    val hours = (safe % 1440) / 60
    return "%02d:%02d".format(days, hours)
  }

  /** Natural wording for a duration: "12 hours", "1 day", "2 days 3 hours". */
  fun describe(minutes: Int): String {
    val (days, hours) = parts(minutes)
    fun unit(value: Int, name: String) = "$value $name" + if (value == 1) "" else "s"
    return when {
      days > 0 && hours > 0 -> "${unit(days, "day")} ${unit(hours, "hour")}"
      days > 0 -> unit(days, "day")
      else -> unit(hours, "hour")
    }
  }

  fun parts(minutes: Int): Pair<Int, Int> {
    val safe = minutes.coerceAtLeast(0)
    return (safe / 1440) to ((safe % 1440) / 60)
  }

  /** Returns total minutes, or null when the fields are invalid or below 00:01. */
  fun fromDaysHours(days: Int, hours: Int): Int? {
    if (days !in 0..MAX_DAYS || hours !in 0..23) return null
    val total = days * 1440 + hours * 60
    return if (total < MIN_MINUTES) null else total
  }
}
