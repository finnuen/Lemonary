package com.finnuen.lemonary

import com.finnuen.lemonary.util.TimeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TimeTextTest {
  private fun millis(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
    LocalDateTime.of(y, m, d, h, min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

  @Test
  fun readsDayFirstDateWithTime() {
    assertEquals(millis(2026, 9, 28, 3, 32), TimeText.parseWhen("28/09/2026 03:32", 0L))
  }

  @Test
  fun readsMonthFirstWhenDayCannotBeMonth() {
    assertEquals(millis(2026, 12, 25), TimeText.parseWhen("12/25/2026", 0L))
  }

  @Test
  fun readsRelativeMinutesAndDays() {
    val now = millis(2026, 12, 26, 12, 0)
    assertEquals(now - 3 * 60_000L, TimeText.parseWhen("3 minutes ago", now))
    assertEquals(now - 2 * 86_400_000L, TimeText.parseWhen("2d ago", now))
    assertEquals(now, TimeText.parseWhen("just now", now))
  }

  @Test
  fun readsIsoAndEpoch() {
    assertEquals(
      java.time.Instant.parse("2026-09-28T03:32:00Z").toEpochMilli(),
      TimeText.parseWhen("2026-09-28T03:32:00Z", 0L),
    )
    val target = millis(2026, 9, 28, 3, 32)
    assertEquals(target, TimeText.parseWhen((target / 1000L).toString(), 0L))
  }

  @Test
  fun readsNamedMonth() {
    assertEquals(millis(2026, 9, 28), TimeText.parseWhen("Sep 28, 2026", 0L))
    assertEquals(millis(2026, 9, 28), TimeText.parseWhen("28 September 2026", 0L))
  }

  @Test
  fun unknownTextIsNullNotNow() {
    assertNull(TimeText.parseWhen("Completed", 123L))
  }
}
