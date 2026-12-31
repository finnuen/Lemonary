package com.finnuen.lemonary.data

import java.util.Locale

sealed interface LibraryGroupFilter {
  data object All : LibraryGroupFilter
  data object Ungrouped : LibraryGroupFilter
  data class Custom(val groupId: Long) : LibraryGroupFilter

  val storageKey: String
    get() = when (this) {
      All -> "all"
      Ungrouped -> "ungrouped"
      is Custom -> "group:$groupId"
    }

  companion object {
    fun fromKey(key: String?): LibraryGroupFilter = when {
      key == "ungrouped" -> Ungrouped
      key != null && key.startsWith("group:") ->
        key.removePrefix("group:").toLongOrNull()?.let { Custom(it) } ?: All
      else -> All
    }
  }
}

/**
 * Visual Library groups are per-entry memberships: a title can belong to
 * several custom groups, and `Ungrouped` shows cards whose entries are in none.
 * The title-key helper is kept only for migrating v10/1.11 backups.
 */
object LibraryGrouping {
  fun isUngrouped(entries: Collection<LibraryItem>, memberships: Collection<LibraryGroupItem>): Boolean {
    if (entries.isEmpty() || memberships.isEmpty()) return true
    val pairs = memberships.mapTo(HashSet()) { it.sourceId to it.itemKey }
    return entries.none { (it.sourceId to it.itemKey) in pairs }
  }

  fun titleKey(title: String, isAnime: Boolean, isNovel: Boolean = false): String {
    val normalized = DuplicateGrouper.baseTitle(title)
      .ifEmpty { DuplicateGrouper.normalize(title) }
      .lowercase(Locale.ROOT)
      .trim()
    val prefix = when (MediaType.of(isAnime, isNovel)) {
      MediaType.ANIME -> "anime|"
      MediaType.NOVEL -> "novel|"
      MediaType.MANGA -> "manga|"
    }
    return prefix + normalized
  }

  fun titleKey(title: String, media: MediaType): String =
    titleKey(title, media == MediaType.ANIME, media == MediaType.NOVEL)

  fun titleKey(item: LibraryItem): String = titleKey(item.title, item.mediaType)
}
