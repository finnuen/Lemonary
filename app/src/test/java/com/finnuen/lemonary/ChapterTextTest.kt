package com.finnuen.lemonary

import com.finnuen.lemonary.util.ChapterText
import com.finnuen.lemonary.util.FaviconFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterTextTest {
  @Test
  fun expandsChapterAbbreviationsOnlyInChapterLabels() {
    assertEquals("Chapter 1/176", ChapterText.expandLabels("Ch.1 / 176"))
    assertEquals("Chapter 1/176", ChapterText.expandLabels("Ch. 1 / 176"))
    assertEquals("Vol. 4 Chapter 40", ChapterText.expandLabels("Vol. 4 Ch. 40"))
    assertEquals("Chapter 59: Detective Cat", ChapterText.expandLabels("Ch. 59: Detective Cat"))
    assertEquals("Chapter 12", ChapterText.expandLabels("Chapter 12"))
    assertEquals("Chapter 1 - Prologue", ChapterText.expandLabels("Ch. 1 - Prologue"))
    assertEquals("Bleach", ChapterText.expandLabels("Bleach"))
  }

  @Test
  fun animeSiteUsesEpisodeAndMangaSiteUsesChapter() {
    assertEquals("Episode 5/12", ChapterText.formatProgress("Ep. 5 / 12", isAnime = true))
    assertEquals("Episode 1/176", ChapterText.formatProgress("Ch.1 / 176", isAnime = true))
    assertEquals("Episode 1/10", ChapterText.formatProgress("EP 1/10", isAnime = true))
    assertEquals("Episode 5/12", ChapterText.formatProgress("Chapter 5 / 12", isAnime = true))
    assertEquals("Vol. 4 Episode 40", ChapterText.formatProgress("Vol. 4 Ch. 40", isAnime = true))
    assertEquals("Chapter 5/12", ChapterText.formatProgress("Ep. 5 / 12", isAnime = false))
    assertEquals("Chapter 5/12", ChapterText.formatProgress("Episode 5 / 12", isAnime = false))
    assertEquals("Chapter 5/12", ChapterText.formatProgress("Eps. 5 / 12", isAnime = false))
  }

  @Test
  fun hasProgressRequiresBothNumbers() {
    assertTrue(ChapterText.hasProgress("Episode 2/12"))
    assertTrue(ChapterText.hasProgress("Chapter 12 / 12"))
    assertTrue(ChapterText.hasProgress("EP 1/10"))
    assertTrue(ChapterText.hasProgress("12 / 176"))
    assertTrue(ChapterText.hasProgress("12 of 176"))
    assertFalse(ChapterText.hasProgress("12"))
    assertFalse(ChapterText.hasProgress("Episode 12"))
    assertFalse(ChapterText.hasProgress("24/7"))
    assertFalse(ChapterText.hasProgress("Rating 8/10"))
  }

  @Test
  fun remainingWorksForEpisodeLabelsToo() {
    assertEquals(7, ChapterText.remaining("Episode 5 / 12"))
    assertEquals(7, ChapterText.remaining("Ep. 5 / 12"))
    assertEquals(9, ChapterText.remaining("Episode 1/10"))
    assertEquals(9, ChapterText.remaining("EP 1/10"))
    assertEquals(9, ChapterText.remaining("Eps. 3 of 12"))
    assertEquals(62, ChapterText.remaining("Episode 14 / 76"))
    assertEquals(164, ChapterText.remaining("12 / 176"))
    assertEquals(164, ChapterText.remaining("12/176"))
    assertEquals(164, ChapterText.remaining("12 of 176"))
    assertEquals(164, ChapterText.remaining("Chapter 12 out of 176"))
    assertNull(ChapterText.remaining("Episode 12 / 12"))
    assertNull(ChapterText.remaining("Episode 12"))
    assertNull(ChapterText.remaining("24/7"))
  }

  @Test
  fun formatProgressHandlesBarePairs() {
    assertEquals("Chapter 12/176", ChapterText.formatProgress("12 / 176", isAnime = false))
    assertEquals("Episode 12/176", ChapterText.formatProgress("12/176", isAnime = true))
    assertEquals("Rating 8/10", ChapterText.formatProgress("Rating 8/10", isAnime = false))
  }

  @Test
  fun remainingIsTotalMinusCurrent() {
    assertEquals(175, ChapterText.remaining("Chapter 1 / 176"))
    assertEquals(175, ChapterText.remaining("Ch.1 / 176"))
    assertEquals(176, ChapterText.remaining("Chapter 0 / 176"))
    assertEquals(3, ChapterText.remaining("Chapter 2 / 4.2"))
    assertEquals(88, ChapterText.remaining("Chapter 12 of 100"))
  }

  @Test
  fun remainingNeedsBothNumbersAndHidesAtZero() {
    assertNull(ChapterText.remaining("Chapter 176 / 176"))
    assertNull(ChapterText.remaining("Chapter 59: Detective Cat"))
    assertNull(ChapterText.remaining("Vol. 4 Chapter 40"))
    assertNull(ChapterText.remaining("Chapter 3"))
    assertNull(ChapterText.remaining("Ongoing"))
  }

  @Test
  fun progressCurrentReadsSingleOrPairedLabelsButNotPlainTotals() {
    assertEquals(12.0, ChapterText.progressCurrent("Chapter 12"))
    assertEquals(3.0, ChapterText.progressCurrent("Ch. 3 / 86"))
    assertEquals(2.0, ChapterText.progressCurrent("EP 2/12"))
    assertEquals(40.0, ChapterText.progressCurrent("Vol. 4 Chapter 40"))
    assertNull(ChapterText.progressCurrent("12"))
    assertNull(ChapterText.progressCurrent("Ongoing"))
  }

  @Test
  fun isFinishedRequiresAPairAtOrPastTotal() {
    assertTrue(ChapterText.isFinished("Chapter 12 / 12"))
    assertTrue(ChapterText.isFinished("Episode 10/10"))
    assertTrue(ChapterText.isFinished("Chapter 13 / 12"))
    assertFalse(ChapterText.isFinished("Chapter 11 / 12"))
    assertFalse(ChapterText.isFinished("Chapter 12"))
    assertFalse(ChapterText.isFinished("12"))
  }

  @Test
  fun lastAndLatestChapterLabelsParseAndFormat() {
    assertEquals(18.1, ChapterText.progressCurrent("Last chapter: 18.1"))
    assertEquals(5.0, ChapterText.progressCurrent("Latest chapter: 5 / 12"))
    assertEquals("Chapter 18.1", ChapterText.formatProgress("Last chapter: 18.1", isAnime = false))
    assertEquals("Chapter 5/12", ChapterText.formatProgress("Latest chapter: 5 / 12", isAnime = false))
    assertNull(ChapterText.remaining("Last chapter: 18.1"))
    assertEquals(7, ChapterText.remaining("Latest chapter: 5 / 12"))
  }

  @Test
  fun leadingProgressWordIsRemovedFromDisplayedLabels() {
    assertEquals("Chapter 4/372", ChapterText.formatProgress("Progress: Chapter 4 / 372", isAnime = false))
    assertEquals("Episode 4/372", ChapterText.formatProgress("Progress: Chapter 4 / 372", isAnime = true))
    assertEquals("Chapter 12/176", ChapterText.formatProgress("Reading progress: 12 of 176", isAnime = false))
    assertEquals("Chapter 18.1", ChapterText.formatProgress("Progress: Last chapter: 18.1", isAnime = false))
    assertEquals("N/A (Didn't you read?)", ChapterText.formatProgress("Progress: N/A (Didn't you read?)", isAnime = false))
    assertEquals(368, ChapterText.remainingIncludingZero("Progress: Chapter 4 / 372"))
    assertEquals(368, ChapterText.remainingIncludingZero(ChapterText.formatProgress("Progress: Chapter 4 / 372", false)))
  }

  @Test
  fun completePairsUseAppLabelAndDropSiteExtras() {
    assertEquals("Chapter 4/378", ChapterText.formatProgress("Progress: Chapter 4 / 378 (1.06%)", isAnime = false))
    assertEquals("Episode 4/378", ChapterText.formatProgress("Progress: Chapter 4 / 378 (1.06%)", isAnime = true))
    assertEquals("Chapter 2/13", ChapterText.formatProgress("Ch. 2/13", isAnime = false))
    assertEquals("Episode 2/13", ChapterText.formatProgress("EP 2 of 13", isAnime = true))
    assertEquals("Chapter 4.5/18", ChapterText.formatProgress("4.5 / 18", isAnime = false))
    assertEquals("Rating 8/10", ChapterText.formatProgress("Rating 8/10", isAnime = false))
  }

  @Test
  fun detailedRowProgressFractionAndRemainingCount() {
    assertEquals("4/372", ChapterText.progressFraction("Progress: Chapter 4 / 372"))
    assertEquals("4.5/18", ChapterText.progressFraction("Ch. 4.5 / 18"))
    assertEquals("12/176", ChapterText.progressFraction("12 of 176"))
    assertNull(ChapterText.progressFraction("No tracker"))
    assertEquals(2, ChapterText.remainingIncludingZero("Chapter 3 / 5"))
    assertEquals(1, ChapterText.remainingIncludingZero("Chapter 4 / 5"))
    assertEquals(0, ChapterText.remainingIncludingZero("Chapter 5 / 5"))
    assertNull(ChapterText.remainingIncludingZero("No tracker"))
  }
}

class FaviconFinderTest {
  @Test
  fun prefersAppleTouchPngOverSvg() {
    val html = """
      <html><head>
        <link rel="icon" href="/images/icons/favicon.svg" type="image/svg+xml">
        <link rel="apple-touch-icon" href="/images/icons/apple-touch-icon.png">
      </head></html>
    """.trimIndent()
    assertEquals(
      "https://example.org/images/icons/apple-touch-icon.png",
      FaviconFinder.parseIconUrl(html, "https://example.org/"),
    )
  }

  @Test
  fun readsShortcutIconWithSingleQuotesAndResolvesRelative() {
    val html = """<link rel='shortcut icon' href='assets/icon.png'>"""
    assertEquals(
      "https://example.org/sub/assets/icon.png",
      FaviconFinder.parseIconUrl(html, "https://example.org/sub/page"),
    )
  }

  @Test
  fun prefersTheLargestRasterIconWhenBothAreUsable() {
    val html = """
      <link rel="icon" sizes="32x32" href="/small.png">
      <link rel="icon" sizes="192x192" href="/large.png">
    """.trimIndent()
    assertEquals("https://example.org/large.png", FaviconFinder.parseIconUrl(html, "https://example.org/"))
  }

  @Test
  fun ignoresSvgAndMaskIcons() {
    val html = """
      <link rel="icon" href="/logo.svg" type="image/svg+xml">
      <link rel="mask-icon" href="/mask.svg">
      <link rel="stylesheet" href="/style.css">
    """.trimIndent()
    assertNull(FaviconFinder.parseIconUrl(html, "https://example.org/"))
  }

  @Test
  fun fallbackIsTheSitesOwnFaviconIco() {
    assertEquals("https://example.org/favicon.ico", FaviconFinder.fallbackIconUrl("https://example.org/user/followed"))
    assertNull(FaviconFinder.fallbackIconUrl("not a url"))
  }
}
