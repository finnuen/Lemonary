package com.finnuen.lemonary

import com.finnuen.lemonary.sync.FeedExtraction
import com.finnuen.lemonary.sync.UpdateChecker
import com.finnuen.lemonary.util.UrlTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedExtractionTest {
  @Test
  fun parsesItemsAndResolvesRelativeLinks() {
    val raw = """
      {"items":[
        {"title":"Alpha Story","url":"/title/alpha","cover":"/covers/a.jpg","lines":["Chapter 12","2 days ago"]},
        {"title":"Beta Story","url":"https://example.com/title/beta","cover":"https://cdn.example.com/b.jpg","lines":["Ch. 5"]}
      ],"mode":"json","login":false,"truncated":false}
    """.trimIndent()
    val result = FeedExtraction.parse(raw, "https://example.com/user/followed")
    assertEquals("json", result.mode)
    assertTrue(result.valid)
    assertFalse(result.loginRequired)
    assertEquals(2, result.items.size)
    assertEquals("https://example.com/title/alpha", result.items[0].url)
    assertEquals("https://example.com/covers/a.jpg", result.items[0].cover)
    assertEquals("Chapter 12", result.items[0].subtitle)
    assertEquals("2 days ago", result.items[0].meta)
    assertEquals("https://example.com/title/beta", result.items[1].url)
    assertEquals("Ch. 5", result.items[1].subtitle)
  }

  @Test
  fun signInResultDropsAnyCardsAndFlagsLogin() {
    val raw = """{"items":[{"title":"Public card","url":"/title/x","cover":"/c.jpg","lines":[]}],"mode":"login","login":true,"truncated":false}"""
    val result = FeedExtraction.parse(raw, "https://example.com/user/followed")
    assertTrue(result.loginRequired)
    assertEquals(1, result.items.size) // the JS layer empties items on login; parser keeps what it is given
    assertEquals("login", result.mode)
  }

  @Test
  fun malformedJsonIsAnEmptyResultNotACrash() {
    val result = FeedExtraction.parse("not json", "https://example.com/")
    assertTrue(result.items.isEmpty())
    assertEquals("none", result.mode)
    assertFalse(result.loginRequired)
    assertFalse(result.valid)
  }

  @Test
  fun validEmptyResultIsMarkedValid() {
    val result = FeedExtraction.parse("""{"items":[],"mode":"dom","login":false,"truncated":false}""", "https://example.com/")
    assertTrue(result.items.isEmpty())
    assertTrue(result.valid)
  }

  @Test
  fun itemsWithoutATitleAreSkipped() {
    val raw = """{"items":[{"title":"","url":"/x"},{"title":"Kept","url":"","cover":"","lines":[]}],"mode":"dom","login":false,"truncated":false}"""
    val result = FeedExtraction.parse(raw, "https://example.com/")
    assertEquals(listOf("Kept"), result.items.map { it.title })
  }
}

class UpdateCheckerTest {
  @Test
  fun comparesNumbersNotStrings() {
    assertTrue(UpdateChecker.isNewer("1.10", "1.9"))
    assertFalse(UpdateChecker.isNewer("1.9", "1.10"))
    assertTrue(UpdateChecker.isNewer("0.2", "0.1"))
    assertFalse(UpdateChecker.isNewer("0.1", "0.1"))
  }

  @Test
  fun missingPartsCountAsZero() {
    assertTrue(UpdateChecker.isNewer("1.0.1", "1.0"))
    assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
    assertTrue(UpdateChecker.isNewer("1.0.0", "0.9.9"))
  }
}

class UrlToolsTest {
  @Test
  fun fillsSchemeAndRelativePaths() {
    assertEquals("https://example.org", UrlTools.normalizeInput("example.org"))
    assertEquals("https://example.org/home", UrlTools.normalizeInput("https://example.org/home"))
    assertEquals("https://example.org/user/followed", UrlTools.normalizeInput("/user/followed", "https://example.org/"))
    assertEquals("https://example.org/user/history", UrlTools.normalizeInput("https://example.org/user/history"))
  }

  @Test
  fun rejectsNonWebLinks() {
    assertNull(UrlTools.normalizeInput("javascript:alert(1)"))
    assertNull(UrlTools.normalizeInput(""))
    assertNull(UrlTools.normalizeInput("not a url"))
  }

  @Test
  fun canonicalDropsTrackingAndTrailingSlash() {
    assertEquals(
      "https://example.org/title/alpha?chapter=2",
      UrlTools.canonical("https://Example.org/title/alpha/?utm_source=x&chapter=2#top"),
    )
  }

  @Test
  fun hostHelpers() {
    assertEquals("example.org", UrlTools.hostLabel("https://www.example.org/user/followed"))
    assertEquals("Example", UrlTools.nameFromHost("https://example.org/"))
    assertTrue(UrlTools.hostMatches("https://www.example.org/", "example.org"))
    assertFalse(UrlTools.hostMatches("https://notexample.org/", "example.org"))
  }
}
