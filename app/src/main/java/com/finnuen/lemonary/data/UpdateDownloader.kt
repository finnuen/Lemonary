package com.finnuen.lemonary.data

import android.content.Context
import com.finnuen.lemonary.sync.UpdateChecker
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The update APK, downloaded into app-private cache with resume.
 *
 * The file is named after the version (`Lemonary_1.9.apk`) and lives under
 * `cacheDir/updates`, never in shared phone storage. A transfer writes
 * `<name>.part` and only renames it when the byte count matches; a cancelled
 * or killed download leaves the part behind, and the next attempt asks for the
 * missing bytes with `Range` instead of starting over.
 *
 * GitHub redirects to its CDN; the size comes from the release API when it was
 * readable, otherwise from the response. A transfer that ends short is an error
 * rather than a file the installer would reject.
 */
object UpdateDownloader {
  private const val TIMEOUT_MS = 15_000
  private const val READ_TIMEOUT_MS = 30_000
  private const val PREFIX = "Lemonary_"

  fun updatesDir(context: Context): File = File(context.cacheDir, "updates")

  fun fileFor(dir: File, version: String): File = File(dir, "${PREFIX}$version.apk")

  /** The finished APK for [version], when one is on disk at [expected] bytes. */
  fun complete(dir: File, version: String, expected: Long): File? {
    val file = fileFor(dir, version)
    if (!file.isFile) return null
    if (expected > 0 && file.length() != expected) return null
    return file
  }

  /**
   * Removes cached update files for versions that are not newer than the
   * running build, so the APK used to update is cleared once the new version
   * launches. Parts and APKs for a newer release are kept so downloads resume.
   */
  fun cleanupInstalled(dir: File, currentVersion: String) {
    dir.listFiles()?.forEach { file ->
      val name = file.name
      if (!name.startsWith(PREFIX)) return@forEach
      val base = name.removePrefix(PREFIX)
      val version = when {
        base.endsWith(".apk.part") -> base.removeSuffix(".apk.part")
        base.endsWith(".apk") -> base.removeSuffix(".apk")
        else -> return@forEach
      }
      if (!UpdateChecker.isNewer(version, currentVersion)) file.delete()
    }
  }

  /**
   * Downloads [version] into [dir], resuming from a part left by an earlier
   * attempt. [onProgress] is the share of the whole APK, resumed bytes included.
   */
  suspend fun download(
    dir: File,
    version: String,
    url: String,
    expected: Long = 0,
    onProgress: (Float) -> Unit = {},
  ): File {
    dir.mkdirs()
    val target = fileFor(dir, version)
    val part = File(dir, target.name + ".part")
    // A run killed between the last byte and the rename left a full part.
    if (expected > 0 && part.length() == expected) {
      moveIntoPlace(part, target)
      prune(dir, target)
      onProgress(1f)
      return target
    }
    var range = if (part.isFile) part.length() else 0L
    var restarted = false
    while (true) {
      val connection = URL(url).openConnection() as HttpURLConnection
      connection.instanceFollowRedirects = true
      connection.connectTimeout = TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.setRequestProperty("User-Agent", "Lemonary")
      try {
        if (range > 0) connection.setRequestProperty("Range", "bytes=$range-")
        val code = connection.responseCode
        // 416: the range is past the end of the file the URL serves.
        if (code == 416 && !restarted) {
          part.delete()
          range = 0
          restarted = true
          continue
        }
        if (code !in 200..299) throw IllegalStateException("GitHub answered $code")
        val append = code == HttpURLConnection.HTTP_PARTIAL && range > 0
        val start = if (append) range else 0L
        if (!append) part.delete()
        val length = connection.contentLengthLong
        val total = when {
          expected > 0 -> expected
          length > 0 -> start + length
          else -> 0L
        }
        var copied = 0L
        connection.inputStream.use { input ->
          FileOutputStream(part, append).use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
              currentCoroutineContext().ensureActive()
              val read = input.read(buffer)
              if (read < 0) break
              output.write(buffer, 0, read)
              copied += read
              if (total > 0) {
                onProgress(((start + copied).toFloat() / total).coerceIn(0f, 1f))
              }
            }
          }
        }
        val size = part.length()
        if (total > 0 && size != total) {
          throw IllegalStateException("The download stopped at $size of $total bytes")
        }
        moveIntoPlace(part, target)
        prune(dir, target)
        onProgress(1f)
        return target
      } finally {
        connection.disconnect()
      }
    }
  }

  private fun moveIntoPlace(part: File, target: File) {
    if (target.exists()) target.delete()
    if (!part.renameTo(target)) {
      part.copyTo(target, overwrite = true)
      part.delete()
    }
  }

  /** Keeps only the APK for the version just downloaded. */
  private fun prune(dir: File, keep: File) {
    dir.listFiles()?.forEach { file ->
      if (file == keep) return@forEach
      if (file.name.startsWith(PREFIX)) file.delete()
    }
  }
}
