package com.finnuen.lemonary

import com.finnuen.lemonary.util.DerivedFeeds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DerivedFeedsTest {
  @Test
  fun detectsChapterAndEpisodeAdvances() {
    assertTrue(DerivedFeeds.isAdvance("Chapter 86", "Chapter 87"))
    assertTrue(DerivedFeeds.isAdvance("Ch.1 / 177", "Ch.2 / 177"))
    assertTrue(DerivedFeeds.isAdvance("Ep 2/12", "EP 3/12"))
    assertTrue(DerivedFeeds.isAdvance("Chapter 10 / 20", "Chapter 12 / 20"))
  }

  @Test
  fun ignoresNonAdvancesAndPlainTotals() {
    assertFalse(DerivedFeeds.isAdvance("Chapter 87", "Chapter 87"))
    assertFalse(DerivedFeeds.isAdvance("Chapter 87", "Chapter 86"))
    assertFalse(DerivedFeeds.isAdvance("12", "13"))
    assertFalse(DerivedFeeds.isAdvance("Chapter 5", "Ongoing"))
    assertFalse(DerivedFeeds.isAdvance("Chapter 5", "Vol. 2"))
  }
}
