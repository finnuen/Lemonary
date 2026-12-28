package com.finnuen.lemonary

import androidx.compose.ui.graphics.Color
import com.finnuen.lemonary.data.UpdateDownloader
import com.finnuen.lemonary.sync.UpdateChecker
import com.finnuen.lemonary.ui.MarkdownBlock
import com.finnuen.lemonary.ui.markdownBlocks
import com.finnuen.lemonary.ui.markdownInline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateCheckerReleaseTest {
  private fun release(tag: String, body: String, draft: Boolean = false, size: Long = 1234) = """
    {
      "tag_name": "$tag",
      "name": "Lemonary v$tag",
      "body": "$body",
      "html_url": "https://github.com/finnuen/Lemonary/releases/tag/$tag",
      "draft": $draft,
      "prerelease": false,
      "assets": [{
        "name": "Lemonary.apk",
        "browser_download_url": "https://github.com/finnuen/Lemonary/releases/download/$tag/Lemonary.apk",
        "size": $size
      }]
    }
  """.trimIndent()

  @Test
  fun parsesSingleReleaseNotesAndAsset() {
    val result = UpdateChecker.parseRelease(release("1.9", "- **New thing**"), "1.9")
    assertEquals("1.9", result.latest)
    assertEquals("- **New thing**", result.notes)
    assertEquals("https://github.com/finnuen/Lemonary/releases/tag/1.9", result.downloadUrl)
    assertEquals(
      "https://github.com/finnuen/Lemonary/releases/download/1.9/Lemonary.apk",
      result.assetUrl,
    )
    assertEquals(1234L, result.assetSize)
  }

  @Test
  fun releaseListCollectsEveryMissedReleaseNewestFirst() {
    val body = "[${release("1.10", "- **Ten**")},${release("1.9", "- **Nine**")}," +
      "${release("1.8", "- **Old**")},${release("1.11", "- **Draft**", draft = true)}]"
    val result = UpdateChecker.parseReleases(body, current = "1.8", tag = "1.10")
    assertEquals("1.10", result.latest)
    assertTrue(result.notes.startsWith("# 1.10\n\n- **Ten**"))
    assertTrue(result.notes.contains("# 1.9\n\n- **Nine**"))
    assertFalse(result.notes.contains("Old"))
    assertFalse(result.notes.contains("Draft"))
    assertEquals(1234L, result.assetSize)
  }

  @Test
  fun singleMissedReleaseHasNoVersionHeading() {
    val body = "[${release("1.9", "- **Only**")}]"
    val result = UpdateChecker.parseReleases(body, current = "1.8", tag = "1.9")
    assertEquals("- **Only**", result.notes)
  }
}

class ReleaseNotesTest {
  @Test
  fun splitsHeadingsBulletsAndIndentedExplanations() {
    val blocks = markdownBlocks("# 1.9\n\n- **Headline**\n  Explanation line\n\nSHA256: `abc`")
    assertEquals(3, blocks.size)
    assertEquals(MarkdownBlock.Heading("1.9"), blocks[0])
    assertEquals(MarkdownBlock.Bullet("**Headline**", "Explanation line"), blocks[1])
    assertTrue(blocks[2] is MarkdownBlock.Paragraph)
  }

  @Test
  fun inlineStripsMarkdownSyntaxForDisplayText() {
    val text = markdownInline("**Bold** `code` *italic* [link](https://example.org)", Color.Black, Color.DarkGray)
    assertEquals("Bold code italic link", text.text)
  }
}

class UpdateDownloaderTest {
  @Test
  fun completeRequiresExpectedSize() {
    val dir = createTempDir()
    try {
      val file = UpdateDownloader.fileFor(dir, "1.9")
      file.writeBytes(ByteArray(10))
      assertEquals(file, UpdateDownloader.complete(dir, "1.9", 10))
      assertNull(UpdateDownloader.complete(dir, "1.9", 11))
      assertNull(UpdateDownloader.complete(dir, "1.10", 10))
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun cleanupRemovesInstalledAndOlderCacheFilesButKeepsNewer() {
    val dir = createTempDir()
    try {
      val installed = UpdateDownloader.fileFor(dir, "1.9").apply { writeBytes(ByteArray(4)) }
      val installedPart = File(dir, "Lemonary_1.9.apk.part").apply { writeBytes(ByteArray(2)) }
      val older = UpdateDownloader.fileFor(dir, "1.8").apply { writeBytes(ByteArray(4)) }
      val newer = UpdateDownloader.fileFor(dir, "1.10").apply { writeBytes(ByteArray(4)) }
      val newerPart = File(dir, "Lemonary_1.10.apk.part").apply { writeBytes(ByteArray(2)) }
      UpdateDownloader.cleanupInstalled(dir, "1.9")
      assertFalse(installed.exists())
      assertFalse(installedPart.exists())
      assertFalse(older.exists())
      assertTrue(newer.exists())
      assertTrue(newerPart.exists())
    } finally {
      dir.deleteRecursively()
    }
  }
}
