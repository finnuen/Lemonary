package com.finnuen.lemonary.data

/** One title row returned by the unified Browse search. */
data class SearchResultItem(
  val sourceId: Long,
  val sourceName: String,
  val sourceIconUrl: String? = null,
  val sourceIsAnime: Boolean = false,
  val sourceIsNovel: Boolean = false,
  val title: String,
  val url: String,
  val cover: String = "",
  val subtitle: String = "",
) {
  val mediaType: MediaType get() = MediaType.of(sourceIsAnime, sourceIsNovel)
}

/** One source whose own search page could not be read; the UI offers its main page. */
data class SearchFailure(
  val sourceId: Long,
  val sourceName: String,
  val homeUrl: String,
  val message: String = "",
)

data class SiteSearchUiState(
  val query: String = "",
  val running: Boolean = false,
  val results: List<SearchResultItem> = emptyList(),
  val failures: List<SearchFailure> = emptyList(),
) {
  val active: Boolean get() = query.isNotEmpty()
}
