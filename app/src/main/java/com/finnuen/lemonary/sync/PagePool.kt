package com.finnuen.lemonary.sync

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

data class LoadResult(
  val extraction: FeedExtraction?,
  val retried: Boolean = false,
  val retrySucceeded: Boolean = false,
)

/**
 * Bounded pool of [PageReader]s. The foreground app attaches the three hidden
 * Compose WebViews; background sync attaches one sequential headless WebView.
 */
class PagePool(val maxWorkers: Int) {
  private val readers = arrayOfNulls<PageReader>(maxWorkers)
  private val ids = Channel<Int>(capacity = maxWorkers).also { channel ->
    repeat(maxWorkers) { channel.trySend(it) }
  }

  fun attach(index: Int, reader: PageReader) {
    if (index in readers.indices) readers[index] = reader
  }

  fun detach(index: Int, reader: PageReader) {
    if (index in readers.indices && readers[index] === reader) {
      readers[index] = null
      reader.cancel("Sync stopped")
    }
  }

  fun readerAt(index: Int): PageReader? = readers.getOrNull(index)

  fun hasAnyReader(): Boolean = readers.any { it != null }

  /**
   * Loads one URL, optionally retrying a failed read once. Only a null
   * extraction (timeout / load error) is retried; sign-in walls and settled
   * empty pages are returned untouched.
   */
  suspend fun load(url: String, retryEnabled: Boolean): LoadResult {
    val first = withReader { it.loadAndExtract(url) } ?: return LoadResult(null)
    if (first != null || !retryEnabled) return LoadResult(first)
    delay(RETRY_DELAY_MS)
    val second = withReader { it.loadAndExtract(url) }
    return if (second != null) {
      LoadResult(second, retried = true, retrySucceeded = true)
    } else {
      LoadResult(null, retried = true, retrySucceeded = false)
    }
  }

  suspend fun search(homeUrl: String, query: String, searchScript: String): FeedExtraction? =
    withReader { it.searchAndExtract(homeUrl, query, searchScript) }

  private suspend fun <T> withReader(block: suspend (PageReader) -> T): T? {
    val index = ids.receive()
    val reader = readers.getOrNull(index)
    return try {
      if (reader == null) null else block(reader)
    } finally {
      runCatching { reader?.webView?.stopLoading() }
      ids.send(index)
    }
  }

  fun close() {
    ids.close()
  }

  companion object {
    private const val RETRY_DELAY_MS = 1_000L
  }
}
