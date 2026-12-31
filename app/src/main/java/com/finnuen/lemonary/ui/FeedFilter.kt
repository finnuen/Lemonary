package com.finnuen.lemonary.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted

/** The media-aware filter used by Library, Updates and History. */
sealed interface FeedFilter {
  data object All : FeedFilter
  data object Manga : FeedFilter
  data object Anime : FeedFilter
  data object Novel : FeedFilter
  data class Site(val id: Long) : FeedFilter

  fun matches(sourceId: Long, media: MediaType): Boolean = when (this) {
    All -> true
    Manga -> media == MediaType.MANGA
    Anime -> media == MediaType.ANIME
    Novel -> media == MediaType.NOVEL
    is Site -> id == sourceId
  }

  /** Falls back to All when the chosen type or site no longer exists. */
  fun resolvedAgainst(sources: List<Source>): FeedFilter {
    val valid = when (this) {
      All -> true
      Manga -> sources.any { it.mediaType == MediaType.MANGA }
      Anime -> sources.any { it.mediaType == MediaType.ANIME }
      Novel -> sources.any { it.mediaType == MediaType.NOVEL }
      is Site -> sources.any { it.id == id }
    }
    return if (valid) this else All
  }
}

/**
 * Shared dropdown menu: All, then Manga with its site rows, Anime with its site
 * rows, Novel with its site rows. Empty sections are omitted; no section header
 * words are drawn.
 */
@Composable
fun FeedFilterMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  sources: List<Source>,
  selected: FeedFilter,
  onSelect: (FeedFilter) -> Unit,
) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    containerColor = InkRaised,
  ) {
    val mangaSites = sources.filter { it.mediaType == MediaType.MANGA }
    val animeSites = sources.filter { it.mediaType == MediaType.ANIME }
    val novelSites = sources.filter { it.mediaType == MediaType.NOVEL }

    TypeFilterItem("All", null, selected == FeedFilter.All) {
      onSelect(FeedFilter.All)
      onDismissRequest()
    }

    if (mangaSites.isNotEmpty()) {
      TypeFilterItem("Manga", Icons.Rounded.MenuBook, selected == FeedFilter.Manga) {
        onSelect(FeedFilter.Manga)
        onDismissRequest()
      }
      mangaSites.forEach { source ->
        SiteFilterItem(
          source = source,
          selected = selected == FeedFilter.Site(source.id),
          onClick = {
            onSelect(FeedFilter.Site(source.id))
            onDismissRequest()
          },
        )
      }
    }

    if (animeSites.isNotEmpty()) {
      TypeFilterItem("Anime", Icons.Rounded.PlayArrow, selected == FeedFilter.Anime) {
        onSelect(FeedFilter.Anime)
        onDismissRequest()
      }
      animeSites.forEach { source ->
        SiteFilterItem(
          source = source,
          selected = selected == FeedFilter.Site(source.id),
          onClick = {
            onSelect(FeedFilter.Site(source.id))
            onDismissRequest()
          },
        )
      }
    }

    if (novelSites.isNotEmpty()) {
      TypeFilterItem("Novel", Icons.Rounded.AutoStories, selected == FeedFilter.Novel) {
        onSelect(FeedFilter.Novel)
        onDismissRequest()
      }
      novelSites.forEach { source ->
        SiteFilterItem(
          source = source,
          selected = selected == FeedFilter.Site(source.id),
          onClick = {
            onSelect(FeedFilter.Site(source.id))
            onDismissRequest()
          },
        )
      }
    }
  }
}

/** The same ordered filter choices rendered as plain rows for the Library drawer. */
@Composable
fun FeedFilterOptions(
  sources: List<Source>,
  selected: FeedFilter,
  onSelect: (FeedFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier) {
    val mangaSites = sources.filter { it.mediaType == MediaType.MANGA }
    val animeSites = sources.filter { it.mediaType == MediaType.ANIME }
    val novelSites = sources.filter { it.mediaType == MediaType.NOVEL }
    DrawerFilterRow("All", null, selected == FeedFilter.All) { onSelect(FeedFilter.All) }
    if (mangaSites.isNotEmpty()) {
      DrawerFilterRow("Manga", Icons.Rounded.MenuBook, selected == FeedFilter.Manga) {
        onSelect(FeedFilter.Manga)
      }
      mangaSites.forEach { source ->
        DrawerSiteRow(source, selected == FeedFilter.Site(source.id)) { onSelect(FeedFilter.Site(source.id)) }
      }
    }
    if (animeSites.isNotEmpty()) {
      DrawerFilterRow("Anime", Icons.Rounded.PlayArrow, selected == FeedFilter.Anime) {
        onSelect(FeedFilter.Anime)
      }
      animeSites.forEach { source ->
        DrawerSiteRow(source, selected == FeedFilter.Site(source.id)) { onSelect(FeedFilter.Site(source.id)) }
      }
    }
    if (novelSites.isNotEmpty()) {
      DrawerFilterRow("Novel", Icons.Rounded.AutoStories, selected == FeedFilter.Novel) {
        onSelect(FeedFilter.Novel)
      }
      novelSites.forEach { source ->
        DrawerSiteRow(source, selected == FeedFilter.Site(source.id)) { onSelect(FeedFilter.Site(source.id)) }
      }
    }
  }
}

@Composable
private fun DrawerFilterRow(label: String, icon: ImageVector?, selected: Boolean, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, tint = if (selected) Lavender else TextMuted, modifier = Modifier.width(20.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text = label,
      modifier = Modifier.weight(1f),
      color = if (selected) Lavender else TextMain,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender)
  }
}

@Composable
private fun DrawerSiteRow(source: Source, selected: Boolean, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(start = 28.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SourceIcon(name = source.name, iconUrl = source.iconUrl, size = 20.dp)
    Spacer(Modifier.width(8.dp))
    Text(
      text = source.name,
      modifier = Modifier.weight(1f),
      color = if (selected) Lavender else TextMain,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender)
  }
}

@Composable
private fun TypeFilterItem(label: String, icon: ImageVector?, selected: Boolean, onClick: () -> Unit) {
  val tint = if (selected) Lavender else TextMain
  DropdownMenuItem(
    text = {
      Text(
        text = label,
        color = tint,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon = icon?.let {
      { Icon(it, contentDescription = null, tint = if (selected) Lavender else TextMuted) }
    },
    trailingIcon = if (selected) {
      { Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender) }
    } else {
      null
    },
    onClick = onClick,
  )
}

@Composable
private fun SiteFilterItem(source: Source, selected: Boolean, onClick: () -> Unit) {
  DropdownMenuItem(
    text = {
      Text(
        text = source.name,
        color = if (selected) Lavender else TextMain,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon = {
      SourceIcon(name = source.name, iconUrl = source.iconUrl, size = 20.dp)
    },
    trailingIcon = if (selected) {
      { Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender) }
    } else {
      null
    },
    contentPadding = PaddingValues(start = 26.dp, end = 12.dp),
    onClick = onClick,
  )
}
