package com.finnuen.lemonary.sync

import com.finnuen.lemonary.data.AppRepository
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class SourceSyncOutcome(val loginNeeded: Boolean, val hadWarning: Boolean)

/**
 * Syncs sources through a [PagePool] and writes results, derived feeds and a
 * readable sync log through [AppRepository]. Used by both the foreground
 * ViewModel and the WorkManager background worker.
 */
class FeedSyncer(
  private val repo: AppRepository,
  private val pool: PagePool,
  private val retryEnabled: () -> Boolean,
) {
  suspend fun syncSource(
    source: Source,
    now: Long,
    kinds: Set<FeedKind>? = null,
    markDerivedUpdatesSeen: Boolean = false,
  ): SourceSyncOutcome {
    val partial = kinds != null
    val warnings = mutableListOf<String>()
    val notes = mutableListOf<String>()
    var reachedAnything = false

    val attempted = FeedKind.entries.filter { kind ->
      (kinds == null || kind in kinds) && !source.urlFor(kind).isNullOrBlank()
    }
    if (attempted.isEmpty()) return SourceSyncOutcome(loginNeeded = false, hadWarning = false)

    // Start every linked feed of this source at once. The pool bounds real
    // parallelism at three pages and the caller keeps sources sequential.
    val outcomes: List<Pair<FeedKind, LoadResult>> = coroutineScope {
      attempted.map { kind ->
        val url = source.urlFor(kind).orEmpty()
        kind to async { pool.load(url, retryEnabled()) }
      }.map { (kind, job) -> kind to job.await() }
    }

    // One sign-in wall for any feed means the session is not usable; do not
    // store the other feeds' results from that same pass.
    if (outcomes.any { it.second.extraction?.loginRequired == true }) {
      for ((kind, load) in outcomes) {
        val wall = load.extraction?.loginRequired == true
        log(source, kind, "signin", if (wall) "sign in to sync" else "skipped — sign in required", now)
      }
      withContext(Dispatchers.IO) {
        repo.finishSync(source.id, needsLogin = true, error = "Sign in to sync", info = null, syncedAt = null)
      }
      return SourceSyncOutcome(loginNeeded = true, hadWarning = false)
    }

    for ((kind, load) in outcomes) {
      val result = load.extraction
      if (result == null || !result.valid) {
        warnings += "${kind.label}: couldn't read the page"
        val message = if (load.retried) "couldn't read the page (retried once)" else "couldn't read the page"
        log(source, kind, "error", message, now)
        continue
      }
      reachedAnything = true
      if (result.items.isEmpty()) {
        // A rendered page with no entries is not an error: a fresh account or
        // a quiet week looks exactly like this. Keep it as a quiet note, but a
        // successful empty Library read still clears stale Library rows.
        if (kind == FeedKind.LIBRARY) {
          withContext(Dispatchers.IO) {
            repo.applyLibrary(source.id, emptyList(), now, prune = !result.truncated)
          }
        }
        notes += "${kind.label} page is empty"
        log(source, kind, "empty", "page is empty", now)
        continue
      }
      val retryNote = if (load.retrySucceeded) " · retry succeeded" else ""
      when (kind) {
        FeedKind.LIBRARY -> {
          val prune = !result.truncated
          val changes = withContext(Dispatchers.IO) {
            val list = repo.applyLibrary(source.id, result.items, now, prune)
            // Library-derived feeds only apply when no real page is linked.
            if (source.usesLibraryUpdates) {
              for (change in list) repo.insertDerivedUpdate(source.id, change, now, seen = markDerivedUpdatesSeen)
            }
            if (source.usesLibraryHistory) {
              for (change in list) repo.insertDerivedHistory(source.id, change, now)
            }
            list
          }
          val derived = if (changes.isNotEmpty()) {
            val parts = buildList {
              if (source.usesLibraryUpdates) add("${changes.size} update${if (changes.size == 1) "" else "s"}")
              if (source.usesLibraryHistory) add("${changes.size} history")
            }
            if (parts.isEmpty()) "" else " · " + parts.joinToString(", ")
          } else {
            ""
          }
          log(source, kind, "ok", "${result.items.size} entries$retryNote$derived", now)
        }
        FeedKind.UPDATES -> {
          withContext(Dispatchers.IO) { repo.applyUpdates(source.id, result.items, now) }
          log(source, kind, "ok", "${result.items.size} entries$retryNote", now)
        }
        FeedKind.HISTORY -> {
          withContext(Dispatchers.IO) { repo.applyHistory(source.id, result.items, now) }
          log(source, kind, "ok", "${result.items.size} entries$retryNote", now)
        }
      }
    }

    withContext(Dispatchers.IO) {
      // A partial refresh only knows about the feeds it loaded; keep notes
      // and warnings for the skipped feeds instead of clearing them.
      val error = warnings.joinToString("; ").takeIf { it.isNotBlank() }
        ?: if (partial) source.lastError else null
      val info = notes.joinToString("; ").takeIf { it.isNotBlank() }
        ?: if (partial) source.lastInfo else null
      repo.finishSync(
        source.id,
        needsLogin = false,
        error = error,
        info = info,
        syncedAt = if (reachedAnything) now else null,
      )
    }
    return SourceSyncOutcome(loginNeeded = false, hadWarning = warnings.isNotEmpty())
  }

  private suspend fun log(source: Source, kind: FeedKind, outcome: String, message: String, now: Long) {
    withContext(Dispatchers.IO) {
      repo.appendSyncLog(source.id, source.name, kind.key, outcome, message, now)
    }
  }
}
