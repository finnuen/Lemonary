package com.finnuen.lemonary.sync

import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub for the newest release tag by following the redirect from
 * /releases/latest with redirects disabled. No JSON parser and no API quota.
 * Any failure returns null: an update check must never interrupt the app.
 */
object UpdateChecker {
  private const val LATEST_URL = "https://github.com/finnuen/Lemonary/releases/latest"
  private val versionTagRegex = Regex("""^\d+(\.\d+)*$""")

  fun fetchLatestVersion(): String? {
    var connection: HttpURLConnection? = null
    return try {
      connection = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 5_000
        readTimeout = 5_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Lemonary")
      }
      val code = connection.responseCode
      if (code !in 300..399) return null
      val location = connection.getHeaderField("Location") ?: return null
      val tag = location.trimEnd('/').substringAfterLast('/').removePrefix("v")
      if (versionTagRegex.matches(tag)) tag else null
    } catch (_: Exception) {
      null
    } finally {
      connection?.disconnect()
    }
  }

  /** True when [remote] is strictly newer than [local]; both are dotted numbers. */
  fun isNewer(remote: String, local: String): Boolean {
    val a = remote.split('.').map { it.toIntOrNull() ?: 0 }
    val b = local.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
      val x = a.getOrElse(i) { 0 }
      val y = b.getOrElse(i) { 0 }
      if (x != y) return x > y
    }
    return false
  }
}
