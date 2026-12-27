package com.finnuen.lemonary

import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceSetupTest {
  private fun source(library: String? = null, updates: String? = null, history: String? = null, skipped: Boolean = false) = Source(
    id = 1,
    name = "Site",
    homeUrl = "https://example.org/",
    libraryUrl = library,
    updatesUrl = updates,
    historyUrl = history,
    updatesSkipped = skipped,
  )

  @Test
  fun newSiteNeedsOnlyTheLibraryLink() {
    val s = source()
    assertFalse(s.isSetupComplete)
    assertTrue(s.usesLibraryUpdates)
    assertTrue(s.usesLibraryHistory)
  }

  @Test
  fun libraryLinkAloneCompletesSetup() {
    val s = source(library = "https://example.org/library")
    assertTrue(s.isSetupComplete)
    assertTrue(s.usesLibraryUpdates)
    assertTrue(s.usesLibraryHistory)
  }

  @Test
  fun explicitLinksOverrideLibraryDerivedFeeds() {
    val done = source(
      library = "https://example.org/library",
      updates = "https://example.org/updates",
      history = "https://example.org/history",
    )
    assertTrue(done.isSetupComplete)
    assertFalse(done.usesLibraryUpdates)
    assertFalse(done.usesLibraryHistory)
    assertEquals("https://example.org/updates", done.urlFor(FeedKind.UPDATES))
  }

  @Test
  fun legacySkippedFlagDoesNotChangeCompletion() {
    val missing = source(skipped = true)
    assertFalse(missing.isSetupComplete)
    val done = source(library = "https://example.org/library", skipped = true)
    assertTrue(done.isSetupComplete)
    assertTrue(done.usesLibraryUpdates)
  }
}
