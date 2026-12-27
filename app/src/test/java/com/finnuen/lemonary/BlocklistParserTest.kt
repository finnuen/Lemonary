package com.finnuen.lemonary

import com.finnuen.lemonary.util.BlocklistParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocklistParserTest {
  @Test
  fun parsesHostsFileAndPlainHostLines() {
    val hosts = BlocklistParser.parse(
      sequenceOf(
        "# comment",
        "0.0.0.0 ads.example.com",
        "127.0.0.1 tracker.example.org # trailing",
        "plain.example.net",
        "0.0.0.0 localhost",
        "0.0.0.0 ads.example.com",
        "0.0.0.0 0.0.0.0",
        "::1 ip6-localhost",
        "not a host",
      ),
    )
    assertEquals(setOf("ads.example.com", "tracker.example.org", "plain.example.net"), hosts)
    assertTrue("ads.example.com" in hosts)
    assertFalse("localhost" in hosts)
  }

  @Test
  fun normalizesCaseWildcardAndTrailingDot() {
    assertEquals("ads.example.com", BlocklistParser.normalize("*.Ads.Example.COM."))
    assertNull(BlocklistParser.normalize("localhost"))
    assertNull(BlocklistParser.normalize("127.0.0.1"))
    assertNull(BlocklistParser.normalize("bad_host.example.com"))
    assertNull(BlocklistParser.normalize("single"))
  }
}
