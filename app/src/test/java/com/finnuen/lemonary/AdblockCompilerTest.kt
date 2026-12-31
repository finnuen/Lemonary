package com.finnuen.lemonary

import com.finnuen.lemonary.util.AdblockCompiler
import com.finnuen.lemonary.util.AdblockMatcher
import com.finnuen.lemonary.util.UrlTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockCompilerTest {
  private val lists = AdblockCompiler.compile(
    sequenceOf(
      "! comment",
      "||traffmovie.com^",
      "||scripts.adeqmedia.com/master.js\$script",
      "@@||allowed.example.com^",
      "/prebid-*\$script",
      "##.ad-banner",
      "##html",
      "example.com##.site-specific",
      "/ads/prebid8-\$script",
    ),
  )

  @Test
  fun blocksAdHostsAndRespectsExceptions() {
    assertTrue(AdblockMatcher.hostBlocked("traffmovie.com", lists))
    assertTrue(AdblockMatcher.hostBlocked("cdn.traffmovie.com", lists))
    assertFalse(AdblockMatcher.hostBlocked("allowed.example.com", lists))
    assertFalse(AdblockMatcher.hostBlocked("example.org", lists))
  }

  @Test
  fun matchesHostPathsAndGenericUrlPatterns() {
    assertTrue(AdblockMatcher.urlBlocked("https://scripts.adeqmedia.com/master.js", lists))
    assertTrue(AdblockMatcher.urlBlocked("https://site.example/assets/prebid-ads.js", lists))
    assertFalse(AdblockMatcher.urlBlocked("https://site.example/main.js", lists))
  }

  @Test
  fun keepsOnlyGenericCosmeticSelectors() {
    assertTrue(".ad-banner" in lists.cosmetic)
    assertFalse("html" in lists.cosmetic)
    assertFalse(".site-specific" in lists.cosmetic)
  }

  @Test
  fun wildcardSeparatorMatchingWorks() {
    assertTrue(AdblockMatcher.wildcardMatchSubstring("/ads/*", "https://example.org/ads/banner.png"))
    assertFalse(AdblockMatcher.wildcardMatchSubstring("/ads/*", "https://example.org/content.png"))
  }

  @Test
  fun supportsDomainScopedThirdPartyAndExceptionRules() {
    val rules = AdblockCompiler.compile(
      sequenceOf(
        "||ads.example.net^\$domain=site.example",
        "||tracker.example.net/pixel\$third-party",
        "@@||ads.example.net^\$domain=allowed.example",
        "/adframe/[0-9]+\\.js/\$script",
      ),
    )
    assertTrue(AdblockMatcher.urlBlocked("https://ads.example.net/banner.js", rules, "site.example", "script"))
    assertFalse(AdblockMatcher.urlBlocked("https://ads.example.net/banner.js", rules, "other.example", "script"))
    assertFalse(AdblockMatcher.urlBlocked("https://ads.example.net/banner.js", rules, "allowed.example", "script"))
    assertTrue(AdblockMatcher.urlBlocked("https://tracker.example.net/pixel.gif", rules, "site.example", "image"))
    assertFalse(AdblockMatcher.urlBlocked("https://tracker.example.net/pixel.gif", rules, "tracker.example.net", "image"))
    assertTrue(AdblockMatcher.urlBlocked("https://cdn.example.com/adframe/12.js", rules, "site.example", "script"))
  }

  @Test
  fun supportsDomainCosmeticProceduralAndScriptlets() {
    val rules = AdblockCompiler.compile(
      sequenceOf(
        "##.generic-ad",
        "example.com##.site-banner",
        "example.com#@#.generic-ad",
        "example.com##.sponsored:has-text(Sponsored)",
        "example.com##+js(set-constant, adsEnabled, false)",
        "example.com##+js(unknown-scriptlet, foo)",
      ),
    )
    assertTrue(".generic-ad" in rules.cosmetic)
    assertTrue(".site-banner" in AdblockMatcher.matchingCosmeticSelectors("example.com", rules))
    assertFalse(".generic-ad" in AdblockMatcher.matchingCosmeticSelectors("example.com", rules))
    assertTrue(".generic-ad" in AdblockMatcher.matchingCosmeticSelectors("other.com", rules))
    assertTrue(".sponsored:has-text(Sponsored)" in AdblockMatcher.matchingCosmeticSelectors("example.com", rules))
    assertTrue(rules.scriptlets.any { it.name == "set-constant" })
    assertFalse(rules.scriptlets.any { it.name == "unknown-scriptlet" })
  }

  @Test
  fun tokenIndexFindsOverlappingAndAlwaysRules() {
    val lists = com.finnuen.lemonary.util.AdblockLists(
      urlRules = listOf(
        com.finnuen.lemonary.util.UrlRule("*abc*", "abc"),
        com.finnuen.lemonary.util.UrlRule("*bcd*", "bcd"),
        com.finnuen.lemonary.util.UrlRule("*cde*", "cde"),
        com.finnuen.lemonary.util.UrlRule("*always*", ""),
      ),
    )
    assertTrue(AdblockMatcher.urlBlocked("https://example.org/xabcdy", lists))
    assertTrue(AdblockMatcher.urlBlocked("https://example.org/bcd", lists))
    assertTrue(AdblockMatcher.urlBlocked("https://example.org/cde", lists))
    assertTrue(AdblockMatcher.urlBlocked("https://example.org/always", lists))
    assertFalse(AdblockMatcher.urlBlocked("https://example.org/none", lists))
  }

  @Test
  fun cosmeticIndexMatchesSubdomainsExclusionsAndExceptions() {
    val rules = AdblockCompiler.compile(
      sequenceOf(
        "##.generic",
        "example.com##.site-banner",
        "~bad.example.com##.not-on-bad",
        "example.com#@#.site-banner",
      ),
    )
    val good = AdblockMatcher.matchingCosmeticSelectors("sub.example.com", rules)
    assertTrue(".site-banner" !in good)
    assertTrue(".not-on-bad" in good)
    assertTrue(".generic" in good)
    val bad = AdblockMatcher.matchingCosmeticSelectors("bad.example.com", rules)
    assertTrue(".not-on-bad" !in bad)
    assertTrue(".generic" in bad)
  }

  @Test
  fun fastHostAndPathMatchUriForNormalUrls() {
    assertEquals("example.com", UrlTools.fastHost("https://user:pass@Example.com:8080/path/x?q=1"))
    assertEquals("/path/x", UrlTools.fastPathLower("https://user:pass@Example.com:8080/Path/X?q=1#top"))
    assertEquals("", UrlTools.fastHost("about:blank"))
  }

  @Test
  fun sameSeriesUrlsMergeChapterAndTitleLinks() {
    assertTrue(
      UrlTools.sameSeries(
        "https://example.org/manga/123.html",
        "https://example.org/manga/123/chapter-5.html",
      ),
    )
    assertFalse(
      UrlTools.sameSeries(
        "https://example.org/manga/123.html",
        "https://example.org/manga/999.html",
      ),
    )
    assertTrue(
      UrlTools.sameSeries(
        "https://example.org/manga/t7LM",
        "https://example.org/read/t7LM/gCJmOr#rs=p:10",
      ),
    )
    assertTrue(
      UrlTools.sameSeries(
        "https://example.org/manga/t7LM/chapter-5",
        "https://example.org/manga/t7LM/chapter-6",
      ),
    )
    assertFalse(
      UrlTools.sameSeries(
        "https://example.org/manga/abc1",
        "https://example.org/manga/xyz2",
      ),
    )
    assertTrue(
      UrlTools.sameSeriesStrict(
        "https://example.org/novel/example-story",
        "https://example.org/novel/example-story/chapter-0",
      ),
    )
    assertFalse(
      UrlTools.sameSeriesStrict(
        "https://example.org/manga/t7LM",
        "https://example.org/read/t7LM/gCJmOr",
      ),
    )
  }
}
