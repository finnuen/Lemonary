package com.finnuen.lemonary

import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.FeedFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterTest {
  private fun source(id: Long, anime: Boolean) = Source(
    id = id,
    name = "S$id",
    homeUrl = "https://example.org/$id",
    libraryUrl = null,
    updatesUrl = null,
    historyUrl = null,
    isAnime = anime,
  )

  @Test
  fun typeFiltersMatchBySourceType() {
    assertTrue(FeedFilter.All.matches(1, true))
    assertTrue(FeedFilter.All.matches(1, false))
    assertTrue(FeedFilter.Anime.matches(1, true))
    assertFalse(FeedFilter.Anime.matches(1, false))
    assertTrue(FeedFilter.Manga.matches(1, false))
    assertFalse(FeedFilter.Manga.matches(1, true))
  }

  @Test
  fun siteFilterMatchesOnlyThatSource() {
    val filter = FeedFilter.Site(2)
    assertTrue(filter.matches(2, true))
    assertTrue(filter.matches(2, false))
    assertFalse(filter.matches(3, true))
    assertFalse(filter.matches(3, false))
  }

  @Test
  fun filterFallsBackToAllWhenTypeOrSiteDisappears() {
    assertEquals(FeedFilter.All, FeedFilter.Anime.resolvedAgainst(listOf(source(1, false))))
    assertEquals(FeedFilter.Anime, FeedFilter.Anime.resolvedAgainst(listOf(source(1, false), source(2, true))))
    assertEquals(FeedFilter.All, FeedFilter.Site(9).resolvedAgainst(listOf(source(1, true))))
    assertEquals(FeedFilter.Site(2), FeedFilter.Site(2).resolvedAgainst(listOf(source(1, true), source(2, false))))
  }
}
