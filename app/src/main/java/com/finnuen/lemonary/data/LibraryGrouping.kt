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
 * Title-level membership for visual Library groups. A title is one entity:
 * every copy of it (same media type and normalized title), from any source,
 * shares the same custom group.
 */
object LibraryGrouping {
  const val ANIME_PREFIX = "anime|"
  const val MANGA_PREFIX = "manga|"

  fun titleKey(title: String, isAnime: Boolean): String {
    val normalized = DuplicateGrouper.baseTitle(title)
      .ifEmpty { DuplicateGrouper.normalize(title) }
      .lowercase(Locale.ROOT)
      .trim()
    return (if (isAnime) ANIME_PREFIX else MANGA_PREFIX) + normalized
  }

  fun titleKey(item: LibraryItem): String = titleKey(item.title, item.sourceIsAnime)

  fun titleKeys(entries: Collection<LibraryItem>): Set<String> =
    entries.mapTo(LinkedHashSet()) { titleKey(it) }

  /**
   * The custom group containing [entries], or null when the title is
   * ungrouped. Membership is unique per title key, so the first match is it.
   */
  fun groupIdOf(entries: Collection<LibraryItem>, memberships: Collection<LibraryGroupTitle>): Long? {
    if (entries.isEmpty() || memberships.isEmpty()) return null
    val keys = titleKeys(entries)
    return memberships.firstOrNull { it.titleKey in keys }?.groupId
  }

  fun isGrouped(entries: Collection<LibraryItem>, memberships: Collection<LibraryGroupTitle>): Boolean =
    groupIdOf(entries, memberships) != null
}
