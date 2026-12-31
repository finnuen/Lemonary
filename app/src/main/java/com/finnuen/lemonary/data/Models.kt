package com.finnuen.lemonary.data

/** The three optional list pages a user can attach to a site. */
enum class FeedKind(val key: String, val label: String) {
  LIBRARY("library", "Library"),
  UPDATES("updates", "Updates"),
  HISTORY("history", "History"),
}

/** A source's media category; the user-facing order is Manga, Anime, Novel. */
enum class MediaType(val key: String, val label: String) {
  MANGA("manga", "Manga"),
  ANIME("anime", "Anime"),
  NOVEL("novel", "Novel");

  companion object {
    fun of(isAnime: Boolean, isNovel: Boolean): MediaType = when {
      isAnime -> ANIME
      isNovel -> NOVEL
      else -> MANGA
    }

    fun fromKey(key: String?): MediaType = entries.firstOrNull { it.key == key } ?: MANGA
  }
}

data class Source(
  val id: Long,
  val name: String,
  val homeUrl: String,
  val libraryUrl: String?,
  val updatesUrl: String?,
  val historyUrl: String?,
  val pinned: Boolean = false,
  val createdAt: Long = 0L,
  val lastSyncAt: Long? = null,
  val needsLogin: Boolean = false,
  val lastError: String? = null,
  val lastInfo: String? = null,
  val iconUrl: String? = null,
  /** True when the user marked this as an anime site; switches labels to Episode. */
  val isAnime: Boolean = false,
  /** True when the user marked this as a novel site. */
  val isNovel: Boolean = false,
  /**
   * Legacy flag from the old three-step setup. Kept in storage for old
   * databases; the Library link alone determines setup completion now.
   */
  val updatesSkipped: Boolean = false,
) {
  val mediaType: MediaType get() = MediaType.of(isAnime, isNovel)

  fun urlFor(kind: FeedKind): String? = when (kind) {
    FeedKind.LIBRARY -> libraryUrl
    FeedKind.UPDATES -> updatesUrl
    FeedKind.HISTORY -> historyUrl
  }

  fun hasFeed(kind: FeedKind): Boolean = !urlFor(kind).isNullOrBlank()

  val hasAnyFeed: Boolean
    get() = hasFeed(FeedKind.LIBRARY) || hasFeed(FeedKind.UPDATES) || hasFeed(FeedKind.HISTORY)

  /**
   * Only the Library link is required. Without an explicit Updates or History
   * link, those tabs are derived from the Library page's progress changes.
   */
  val isSetupComplete: Boolean
    get() = hasFeed(FeedKind.LIBRARY)

  val usesLibraryUpdates: Boolean get() = !hasFeed(FeedKind.UPDATES)
  val usesLibraryHistory: Boolean get() = !hasFeed(FeedKind.HISTORY)
}

/** A source as typed in the add/edit sheet, before it has an id. */
data class SourceDraft(
  val name: String,
  val homeUrl: String,
  val libraryUrl: String?,
  val updatesUrl: String?,
  val historyUrl: String?,
  val isAnime: Boolean = false,
  val isNovel: Boolean = false,
  val updatesSkipped: Boolean = false,
) {
  val mediaType: MediaType get() = MediaType.of(isAnime, isNovel)

  fun urlFor(kind: FeedKind): String? = when (kind) {
    FeedKind.LIBRARY -> libraryUrl
    FeedKind.UPDATES -> updatesUrl
    FeedKind.HISTORY -> historyUrl
  }
}

/**
 * A card read from a site's list page. [lines] are the text lines found in the
 * card other than the title, in page order (usually chapter/progress then time).
 */
data class ExtractedItem(
  val title: String,
  val url: String,
  val cover: String,
  val lines: List<String> = emptyList(),
) {
  val subtitle: String get() = lines.firstOrNull().orEmpty()
  val meta: String get() = lines.drop(1).firstOrNull().orEmpty()
}

data class LibraryItem(
  val id: Long = 0,
  val sourceId: Long = 0,
  val itemKey: String = "",
  val title: String = "",
  val url: String = "",
  val cover: String = "",
  val subtitle: String = "",
  val meta: String = "",
  val firstSeenAt: Long = 0,
  val lastSeenAt: Long = 0,
  val sourceName: String = "",
  val sourcePinned: Boolean = false,
  val sourceIconUrl: String = "",
  val sourceIsAnime: Boolean = false,
  val sourceIsNovel: Boolean = false,
  /** Last time this title's stored Library chapter/episode label changed. */
  val progressChangedAt: Long = 0L,
  /** Display-only: newest matching History row time, used by "Recently read". */
  val lastReadAt: Long? = null,
) {
  val mediaType: MediaType get() = MediaType.of(sourceIsAnime, sourceIsNovel)
}

data class UpdateItem(
  val id: Long = 0,
  val sourceId: Long = 0,
  val itemKey: String = "",
  val title: String = "",
  val url: String = "",
  val cover: String = "",
  val subtitle: String = "",
  val meta: String = "",
  val firstSeenAt: Long = 0,
  val seenAt: Long? = null,
  val sourceName: String = "",
  val sourceIsAnime: Boolean = false,
  val sourceIsNovel: Boolean = false,
) {
  val mediaType: MediaType get() = MediaType.of(sourceIsAnime, sourceIsNovel)
}

data class HistoryItem(
  val id: Long = 0,
  val sourceId: Long = 0,
  val itemKey: String = "",
  val title: String = "",
  val url: String = "",
  val cover: String = "",
  val subtitle: String = "",
  val meta: String = "",
  val occurredAt: Long = 0,
  val lastSeenAt: Long = 0,
  val hidden: Boolean = false,
  val sourceName: String = "",
  val sourceIsAnime: Boolean = false,
  val sourceIsNovel: Boolean = false,
) {
  val mediaType: MediaType get() = MediaType.of(sourceIsAnime, sourceIsNovel)
}

/** A presentation group: one series, with one entry per source that has it. */
data class SeriesGroup(
  val key: String,
  val entries: List<LibraryItem>,
) {
  val primary: LibraryItem get() = entries.first()
  val isGrouped: Boolean get() = entries.size > 1
}

/** A Library row whose chapter/episode label advanced during a sync. */
data class ProgressChange(
  val title: String,
  val url: String,
  val cover: String,
  val subtitle: String,
)

data class SyncLogEntry(
  val id: Long = 0,
  val sourceId: Long = 0,
  val sourceName: String = "",
  val feed: String = "",
  val outcome: String = "",
  val message: String = "",
  val at: Long = 0,
)

/** Saved login metadata exposed to UI; password stays only in the vault. */
data class SavedLoginSummary(
  val sourceId: Long = 0,
  val username: String = "",
  val updatedAt: Long = 0,
)

data class SavedLogin(
  val sourceId: Long = 0,
  val username: String = "",
  val password: String = "",
  val updatedAt: Long = 0,
)

data class LibraryGroup(
  val id: Long = 0,
  val name: String = "",
)

data class LibraryGroupItem(
  val groupId: Long = 0,
  val sourceId: Long = 0,
  val itemKey: String = "",
)

data class AppSnapshot(
  val sources: List<Source> = emptyList(),
  val library: List<LibraryItem> = emptyList(),
  val updates: List<UpdateItem> = emptyList(),
  val history: List<HistoryItem> = emptyList(),
  val ignoredPairs: Set<String> = emptySet(),
  val syncLog: List<SyncLogEntry> = emptyList(),
  val libraryGroups: List<LibraryGroup> = emptyList(),
  val libraryGroupItems: List<LibraryGroupItem> = emptyList(),
  val savedLogins: List<SavedLoginSummary> = emptyList(),
)
