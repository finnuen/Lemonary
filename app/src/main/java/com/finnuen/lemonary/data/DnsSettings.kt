package com.finnuen.lemonary.data

import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.Locale

/** Pure helpers for the Settings DNS selector and custom DNS validation. */
object DnsSettings {
  const val SYSTEM = "system"
  const val GOOGLE = "google"
  const val CLOUDFLARE = "cloudflare"
  const val CUSTOM_PREFIX = "custom:"

  val presets: List<Pair<String, String>> = listOf(
    SYSTEM to "Internet provider",
    GOOGLE to "Google",
    CLOUDFLARE to "Cloudflare",
  )

  fun customSelection(server: String): String = CUSTOM_PREFIX + server.trim()

  fun customServer(selection: String?): String? {
    if (selection == null || !selection.startsWith(CUSTOM_PREFIX)) return null
    return selection.removePrefix(CUSTOM_PREFIX).trim().takeIf { it.isNotEmpty() }
  }

  fun isActive(selection: String?): Boolean =
    selection != null && selection.isNotBlank() && selection != SYSTEM

  fun label(selection: String?): String {
    val key = selection.orEmpty()
    return when {
      key == GOOGLE -> "Google"
      key == CLOUDFLARE -> "Cloudflare"
      key.startsWith(CUSTOM_PREFIX) -> customServer(key) ?: "Custom DNS"
      else -> "Internet provider"
    }
  }

  fun normalizeCustom(raw: String): String = raw.trim()

  fun sameServer(a: String, b: String): Boolean =
    normalizeCustom(a).lowercase(Locale.ROOT) == normalizeCustom(b).lowercase(Locale.ROOT)

  /** Returns a user-facing error, or null when [raw] is a valid custom DNS. */
  fun validateCustom(raw: String): String? {
    val value = normalizeCustom(raw)
    if (value.isEmpty()) return "Enter a DNS server."
    if (value.any { it.isWhitespace() }) return "DNS server can't contain spaces."
    if (value.startsWith("https://", ignoreCase = true) ||
      value.startsWith("http://", ignoreCase = true)
    ) {
      if (!value.startsWith("https://", ignoreCase = true)) {
        return "DoH URL must start with https://."
      }
      val uri = runCatching { URI(value) }.getOrNull() ?: return "Enter a valid URL."
      if (uri.host.isNullOrBlank()) return "Enter a valid URL."
      return null
    }
    if (isValidIpv4(value)) return null
    if (isValidIpv6(value)) return null
    if (value.count { it == '.' } == 3 && value.all { it.isDigit() || it == '.' }) {
      return "Enter a valid IP address."
    }
    if (isValidHostname(value)) return null
    return "Enter an IP address, hostname, or https:// DNS-over-HTTPS URL."
  }

  private fun isValidIpv4(value: String): Boolean {
    val parts = value.split('.')
    if (parts.size != 4) return false
    return parts.all { part ->
      part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } &&
        (part.toIntOrNull() ?: -1) in 0..255
    }
  }

  private fun isValidIpv6(value: String): Boolean {
    if (!value.contains(':')) return false
    if (!value.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == ':' || it == '.' }) return false
    return runCatching { InetAddress.getByName(value) is Inet6Address }.getOrDefault(false)
  }

  private fun isValidHostname(value: String): Boolean {
    val host = value.trimEnd('.')
    if (host.isEmpty() || host.length > 253 || !host.contains('.')) return false
    val labels = host.split('.')
    if (labels.size < 2) return false
    return labels.all { label ->
      label.isNotEmpty() && label.length <= 63 &&
        label.first().isLetterOrDigit() && label.last().isLetterOrDigit() &&
        label.all { it.isLetterOrDigit() || it == '-' }
    }
  }
}
