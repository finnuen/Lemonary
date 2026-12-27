package com.finnuen.lemonary.util

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream

/**
 * Downloads the compiled EasyList/EasyPrivacy/uBlock rules from the separate
 * finnuen/lemonary-adblock repository first. If that mirror is unavailable or
 * invalid, falls back to fetching the original upstream sources and compiling
 * them locally. The previous list stays intact on any failure.
 */
object BlocklistUpdater {
  private const val MIRROR_ZIP_URL =
    "https://github.com/finnuen/lemonary-adblock/releases/latest/download/lemonary-adblock.zip"
  private const val HOSTS_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
  private const val EASYLIST_URL = "https://easylist.to/easylist/easylist.txt"
  private const val EASYPRIVACY_URL = "https://easylist.to/easylist/easyprivacy.txt"
  private val UBO_URLS = listOf(
    "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
    "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt",
    "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/quick-fixes.txt",
    "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/unbreak.txt",
  )
  private const val MIN_HOSTS = 1000
  private const val MAX_MIRROR_BYTES = 25_000_000L
  private const val MARKER = "adblock_compiled.ok"
  private val MIRROR_FILES = listOf(
    "blocklist_hosts.txt",
    "adblock_hosts.txt",
    "adblock_allow_hosts.txt",
    "adblock_host_paths.txt",
    "adblock_urls.txt",
    "adblock_rules.txt",
    "adblock_exceptions.txt",
    "adblock_regex.txt",
    "adblock_regex_exceptions.txt",
    "adblock_cosmetic.txt",
    "adblock_cosmetic_domains.txt",
    "adblock_cosmetic_exceptions.txt",
    "adblock_scriptlets.txt",
    "adblock_domain_flags.txt",
  )

  data class Result(val hostCount: Int)

  private fun openConnection(url: String, userAgent: String, readTimeoutMs: Int): HttpURLConnection? =
    runCatching {
      (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = readTimeoutMs
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", userAgent)
      }
    }.getOrNull()

  private fun fetchLines(url: String, userAgent: String = "Lemonary"): List<String>? {
    val connection = openConnection(url, userAgent, 30_000) ?: return null
    return try {
      if (connection.responseCode !in 200..299) return null
      connection.inputStream.bufferedReader().use { it.readLines() }
    } catch (_: Exception) {
      null
    } finally {
      runCatching { connection.disconnect() }
    }
  }

  private fun writeText(file: File, text: String) {
    file.bufferedWriter().use { it.write(text) }
  }

  /** Blocking network call; run on Dispatchers.IO. Leaves the old lists intact on failure. */
  fun update(context: Context): Result? {
    val app = context.applicationContext
    val mirrorOk = runCatching { updateFromMirror(app) }.getOrDefault(false)
    if (!mirrorOk) {
      val upstreamOk = runCatching { updateFromUpstream(app) }.getOrDefault(false)
      if (!upstreamOk) return null
    }
    AdBlocker.reload()
    return Result(AdBlocker.hostCount(app))
  }

  private fun updateFromMirror(context: Context): Boolean {
    val dir = context.filesDir
    val tempDir = File(dir, "adblock_mirror_tmp")
    if (tempDir.exists()) tempDir.deleteRecursively()
    if (!tempDir.mkdirs()) return false
    var connection: HttpURLConnection? = null
    return try {
      connection = openConnection(MIRROR_ZIP_URL, "Lemonary", 30_000) ?: return false
      if (connection.responseCode !in 200..299) return false
      val written = HashSet<String>()
      var total = 0L
      ZipInputStream(BufferedInputStream(connection.inputStream)).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
          if (!entry.isDirectory) {
            val name = entry.name.substringAfterLast('/')
            if (name in MIRROR_FILES) {
              val out = File(tempDir, name)
              out.outputStream().use { os ->
                val buffer = ByteArray(8192)
                while (true) {
                  val read = zip.read(buffer)
                  if (read < 0) break
                  total += read
                  if (total > MAX_MIRROR_BYTES) return false
                  os.write(buffer, 0, read)
                }
              }
              written.add(name)
            }
          }
          zip.closeEntry()
          entry = zip.nextEntry
        }
      }
      if (written.size != MIRROR_FILES.size) return false
      val adblockHostCount = File(tempDir, "adblock_hosts.txt").useLines { lines ->
        lines.count { it.isNotBlank() }
      }
      if (adblockHostCount < MIN_HOSTS) return false
      val baseHosts = File(tempDir, "blocklist_hosts.txt").useLines { lines ->
        BlocklistParser.parse(lines)
      }
      if (baseHosts.size < MIN_HOSTS) return false
      for (name in MIRROR_FILES) {
        val src = File(tempDir, name)
        val target = File(dir, name)
        Files.move(src.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
      }
      writeText(File(dir, MARKER), System.currentTimeMillis().toString())
      true
    } catch (_: Exception) {
      false
    } finally {
      runCatching { connection?.disconnect() }
      runCatching { tempDir.deleteRecursively() }
    }
  }

  private fun updateFromUpstream(context: Context): Boolean {
    val hostsLines = fetchLines(HOSTS_URL) ?: return false
    val baseHosts = BlocklistParser.parse(hostsLines.asSequence())
    if (baseHosts.size < MIN_HOSTS) return false
    val easyList = fetchLines(EASYLIST_URL, "Mozilla/5.0") ?: return false
    val easyPrivacy = fetchLines(EASYPRIVACY_URL, "Mozilla/5.0") ?: return false
    val uboLines = UBO_URLS.flatMap { url -> fetchLines(url, "Mozilla/5.0").orEmpty() }
    val compiled = AdblockCompiler.compile((easyList + easyPrivacy + uboLines).asSequence())
    if (compiled.hosts.size < MIN_HOSTS) return false

    val dir = context.filesDir
    val files = mapOf(
      "blocklist_hosts.txt" to buildString {
        append("# Lemonary blocklist snapshot (StevenBlack/hosts, MIT)\n")
        for (host in baseHosts) append(host).append('\n')
      },
      "adblock_hosts.txt" to compiled.hosts.joinToString("\n") + "\n",
      "adblock_allow_hosts.txt" to compiled.allowHosts.joinToString("\n") + "\n",
      "adblock_host_paths.txt" to compiled.hostPaths.entries.flatMap { (host, paths) ->
        paths.map { "$host|$it" }
      }.joinToString("\n") + "\n",
      "adblock_urls.txt" to compiled.urlRules.joinToString("\n") { it.pattern } + "\n",
      "adblock_rules.txt" to compiled.urlRules.joinToString("\n") { AdblockCodec.encodeUrlRule(it) } + "\n",
      "adblock_exceptions.txt" to compiled.urlExceptions.joinToString("\n") { AdblockCodec.encodeUrlRule(it) } + "\n",
      "adblock_regex.txt" to compiled.regexRules.joinToString("\n") { AdblockCodec.encodeRegexRule(it) } + "\n",
      "adblock_regex_exceptions.txt" to compiled.regexExceptions.joinToString("\n") { AdblockCodec.encodeRegexRule(it) } + "\n",
      "adblock_cosmetic.txt" to compiled.cosmetic.joinToString("\n") + "\n",
      "adblock_cosmetic_domains.txt" to compiled.cosmeticRules.joinToString("\n") { AdblockCodec.encodeCosmeticRule(it) } + "\n",
      "adblock_cosmetic_exceptions.txt" to compiled.cosmeticExceptions.joinToString("\n") { AdblockCodec.encodeCosmeticRule(it) } + "\n",
      "adblock_scriptlets.txt" to compiled.scriptlets.joinToString("\n") { AdblockCodec.encodeScriptlet(it) } + "\n",
      "adblock_domain_flags.txt" to buildString {
        compiled.genericHideDomains.forEach { append("g:").append(it).append('\n') }
        compiled.elemHideDomains.forEach { append("e:").append(it).append('\n') }
      },
    )
    return try {
      val temps = files.map { (name, text) ->
        val temp = File(dir, "$name.tmp")
        writeText(temp, text)
        temp to File(dir, name)
      }
      for ((temp, target) in temps) {
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
      }
      writeText(File(dir, MARKER), System.currentTimeMillis().toString())
      true
    } catch (_: Exception) {
      false
    }
  }
}
