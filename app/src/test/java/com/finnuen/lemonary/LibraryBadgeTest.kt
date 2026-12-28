package com.finnuen.lemonary

import com.finnuen.lemonary.util.CoverIndicator
import com.finnuen.lemonary.util.LibraryBadge
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryBadgeTest {
  @Test
  fun pairWithChaptersLeftShowsRemaining() {
    assertEquals(CoverIndicator.REMAINING, LibraryBadge.indicator("Chapter 1 / 177"))
    assertEquals(CoverIndicator.REMAINING, LibraryBadge.indicator("Episode 2/12"))
    assertEquals(CoverIndicator.REMAINING, LibraryBadge.indicator("12 / 176"))
  }

  @Test
  fun finishedPairStillShowsZeroRemaining() {
    assertEquals(CoverIndicator.REMAINING, LibraryBadge.indicator("Chapter 12 / 12"))
    assertEquals(0, com.finnuen.lemonary.util.ChapterText.remainingIncludingZero("Chapter 12 / 12"))
    assertEquals(0, com.finnuen.lemonary.util.ChapterText.remainingIncludingZero("Chapter 13 / 12"))
  }

  @Test
  fun anythingWithoutAReliableTotalFallsBackToNoTracker() {
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("Last chapter: 18.1"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("Chapter 18.1"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("Chapter 12 / 0"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("12"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("WATCHING"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator(""))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("17 hours ago"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("24/7"))
    assertEquals(CoverIndicator.NO_TRACKER, LibraryBadge.indicator("Rating 8/10"))
  }
}
