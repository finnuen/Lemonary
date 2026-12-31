package com.finnuen.lemonary.sync

import com.finnuen.lemonary.data.ExtractedItem
import com.finnuen.lemonary.util.UrlTools
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class FeedExtraction(
  val items: List<ExtractedItem>,
  val mode: String,
  val loginRequired: Boolean,
  val truncated: Boolean,
  /** False when the extractor output could not be parsed at all. */
  val valid: Boolean = true,
) {
  companion object {
    /**
     * Parses the JSON string returned by feed_extractor.js. Relative item URLs
     * are resolved against [pageUrl] so a card always has an absolute target.
     */
    fun parse(rawJson: String, pageUrl: String): FeedExtraction {
      val root = try {
        Json.parseToJsonElement(rawJson).jsonObject
      } catch (_: Exception) {
        return FeedExtraction(emptyList(), "none", false, false, valid = false)
      }
      val items = root["items"]?.jsonArray?.mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        val title = o.str("title").trim()
        if (title.isBlank()) return@mapNotNull null
        val rawUrl = o.str("url").trim()
        val url = if (rawUrl.isBlank()) "" else UrlTools.resolve(pageUrl, rawUrl)
        val rawCover = o.str("cover").trim()
        val cover = if (rawCover.isBlank()) "" else UrlTools.resolve(pageUrl, rawCover)
        val lines = (o["lines"] as? JsonArray)?.mapNotNull { line ->
          (line as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        }?.take(3).orEmpty()
        ExtractedItem(title = title.take(300), url = url.take(1200), cover = cover.take(1200), lines = lines)
      }.orEmpty()
      return FeedExtraction(
        items = items,
        mode = root.str("mode").ifBlank { "none" },
        loginRequired = root["login"]?.jsonPrimitive?.booleanOrNull ?: false,
        truncated = root["truncated"]?.jsonPrimitive?.booleanOrNull ?: false,
        valid = true,
      )
    }

    private fun JsonObject.str(key: String): String =
      (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
  }
}
