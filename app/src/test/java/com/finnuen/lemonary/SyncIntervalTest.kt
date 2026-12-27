package com.finnuen.lemonary

import com.finnuen.lemonary.util.SyncInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncIntervalTest {
  @Test
  fun formatsDaysAndHours() {
    assertEquals("00:12", SyncInterval.format(720))
    assertEquals("00:01", SyncInterval.format(60))
    assertEquals("01:00", SyncInterval.format(1440))
    assertEquals("02:03", SyncInterval.format(2 * 1440 + 3 * 60))
  }

  @Test
  fun parsesAndRejectsBelowOneHour() {
    assertEquals(60, SyncInterval.fromDaysHours(0, 1))
    assertEquals(720, SyncInterval.fromDaysHours(0, 12))
    assertEquals(1440, SyncInterval.fromDaysHours(1, 0))
    assertNull(SyncInterval.fromDaysHours(0, 0))
    assertNull(SyncInterval.fromDaysHours(0, 24))
    assertNull(SyncInterval.fromDaysHours(-1, 5))
    assertNull(SyncInterval.fromDaysHours(100, 0))
  }

  @Test
  fun partsRoundTrips() {
    val (d, h) = SyncInterval.parts(2 * 1440 + 3 * 60 + 59)
    assertEquals(2, d)
    assertEquals(3, h)
  }

  @Test
  fun describeUsesNaturalWording() {
    assertEquals("12 hours", SyncInterval.describe(720))
    assertEquals("1 hour", SyncInterval.describe(60))
    assertEquals("1 day", SyncInterval.describe(1440))
    assertEquals("2 days 3 hours", SyncInterval.describe(2 * 1440 + 3 * 60))
  }
}
