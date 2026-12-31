package com.finnuen.lemonary

import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.FeedFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterTest {
  private fun source(id: Long, media: MediaType = MediaType.MANGA) = Source(
    id = id,
    name = "S$id",
    homeUrl = "https://example.org/$id",
    libraryUrl = null,
    updatesUrl = null,
    historyUrl = null,
    isAnime = media == MediaType.ANIME,
    isNovel = media == MediaType.NOVEL,
  )

  @Test
  fun typeFiltersMatchBySourceType() {
    assertTrue(FeedFilter.All.matches(1, MediaType.MANGA))
    assertTrue(FeedFilter.All.matches(1, MediaType.ANIME))
    assertTrue(FeedFilter.All.matches(1, MediaType.NOVEL))
    assertTrue(FeedFilter.Manga.matches(1, MediaType.MANGA))
    assertFalse(FeedFilter.Manga.matches(1, MediaType.ANIME))
    assertFalse(FeedFilter.Manga.matches(1, MediaType.NOVEL))
    assertTrue(FeedFilter.Anime.matches(1, MediaType.ANIME))
    assertFalse(FeedFilter.Anime.matches(1, MediaType.MANGA))
    assertTrue(FeedFilter.Novel.matches(1, MediaType.NOVEL))
    assertFalse(FeedFilter.Novel.matches(1, MediaType.MANGA))
  }

  @Test
  fun siteFilterMatchesOnlyThatSource() {
    val filter = FeedFilter.Site(2)
    assertTrue(filter.matches(2, MediaType.ANIME))
    assertTrue(filter.matches(2, MediaType.NOVEL))
    assertFalse(filter.matches(3, MediaType.MANGA))
  }

  @Test
  fun filterFallsBackToAllWhenTypeOrSiteDisappears() {
    assertEquals(FeedFilter.All, FeedFilter.Anime.resolvedAgainst(listOf(source(1, MediaType.MANGA))))
    assertEquals(FeedFilter.Anime, FeedFilter.Anime.resolvedAgainst(listOf(source(1, MediaType.MANGA), source(2, MediaType.ANIME))))
    assertEquals(FeedFilter.Novel, FeedFilter.Novel.resolvedAgainst(listOf(source(1, MediaType.NOVEL))))
    assertEquals(FeedFilter.All, FeedFilter.Site(9).resolvedAgainst(listOf(source(1, MediaType.ANIME))))
    assertEquals(FeedFilter.Site(2), FeedFilter.Site(2).resolvedAgainst(listOf(source(1, MediaType.ANIME), source(2, MediaType.MANGA))))
  }
}
