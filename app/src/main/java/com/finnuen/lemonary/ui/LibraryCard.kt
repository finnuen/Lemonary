package com.finnuen.lemonary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finnuen.lemonary.LemonaryUiState
import com.finnuen.lemonary.SyncUiState
import com.finnuen.lemonary.data.AppSettings
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.LibraryDisplayMode
import com.finnuen.lemonary.data.LibraryGroup
import com.finnuen.lemonary.data.LibraryMediaFilter
import com.finnuen.lemonary.data.LibrarySort
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkHigh
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.LavenderSoft
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.ui.theme.WarningAmber as WarningAmberColor
import com.finnuen.lemonary.util.ChapterText
import com.finnuen.lemonary.util.CoverIndicator
import com.finnuen.lemonary.util.LibraryBadge
import com.finnuen.lemonary.util.LibraryOrder
import kotlinx.coroutines.delay

@Composable
internal fun LibraryCard(
  group: SeriesGroup,
  stacked: Boolean,
  compact: Boolean,
  displayMode: LibraryDisplayMode,
  hideIndicator: Boolean,
  selected: Boolean,
  selectMode: Boolean,
  siteBadge: Boolean = false,
) {
  val entry = group.primary
  val indicator = LibraryBadge.indicator(entry.subtitle)
  val remaining = if (indicator == CoverIndicator.REMAINING) ChapterText.remaining(entry.subtitle) else null
  val mediaIcon = if (entry.sourceIsAnime) Icons.Rounded.PlayArrow else Icons.Rounded.MenuBook

  val coverBox: @Composable () -> Unit = {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(0.68f),
    ) {
      if (stacked) {
        Box(
          modifier = Modifier
            .matchParentSize()
            .padding(start = 7.dp, top = 7.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(InkHigh)
            .border(1.dp, InkOutline, RoundedCornerShape(11.dp)),
        )
      }
      CoverImage(
        url = entry.cover,
        title = entry.title,
        modifier = Modifier
          .fillMaxSize()
          .padding(end = if (stacked) 7.dp else 0.dp, bottom = if (stacked) 7.dp else 0.dp),
        shape = RoundedCornerShape(11.dp),
      )
      if (displayMode == LibraryDisplayMode.COMPACT) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(end = if (stacked) 7.dp else 0.dp)
            .clip(RoundedCornerShape(bottomStart = 11.dp, bottomEnd = 11.dp))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
            .padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 6.dp),
        ) {
          Text(
            text = entry.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (siteBadge) {
        Surface(
          modifier = Modifier.align(Alignment.TopStart),
          shape = CircleShape,
          color = Ink.copy(alpha = 0.84f),
        ) {
          Row(
            modifier = Modifier.padding(
              start = if (compact) 4.dp else 5.dp,
              end = if (compact) 5.dp else 6.dp,
              top = 3.dp,
              bottom = 3.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            SourceIcon(
              name = entry.sourceName,
              iconUrl = entry.sourceIconUrl.ifBlank { null },
              size = if (compact) 14.dp else 16.dp,
            )
            Spacer(Modifier.width(if (compact) 3.dp else 4.dp))
            Text(
              text = entry.sourceName,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 9.sp else 10.sp),
              color = TextMain,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.widthIn(max = if (compact) 72.dp else 96.dp),
            )
          }
        }
      } else if (!hideIndicator && indicator != CoverIndicator.NONE) {
        Surface(
          modifier = Modifier.align(Alignment.TopStart),
          shape = CircleShape,
          color = Ink.copy(alpha = 0.84f),
        ) {
          Row(
            modifier = Modifier.padding(
              start = if (compact) 3.dp else 5.dp,
              end = if (compact) 4.dp else 6.dp,
              top = 3.dp,
              bottom = 3.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (indicator == CoverIndicator.REMAINING && remaining != null) {
              SourceIcon(
                name = entry.sourceName,
                iconUrl = entry.sourceIconUrl.ifBlank { null },
                size = 14.dp,
              )
              Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
              Icon(
                imageVector = mediaIcon,
                contentDescription = if (entry.sourceIsAnime) "Anime" else "Manga",
                tint = Lavender,
                modifier = Modifier.size(13.dp),
              )
              Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
              Text(
                text = remaining.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 9.sp else 11.sp),
                color = TextMain,
                fontWeight = FontWeight.SemiBold,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "No tracker",
                tint = WarningAmberColor,
                modifier = Modifier.size(13.dp),
              )
              Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
              Text(
                text = "No tracker",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 8.5.sp else 10.sp),
                color = TextMain,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
            }
          }
        }
      }
      if (stacked) {
        Surface(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp),
          shape = CircleShape,
          color = Ink.copy(alpha = 0.82f),
        ) {
          Text(
            text = "+${group.entries.size - 1}",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = TextMain,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
      if (selected && selectMode) {
        Box(
          modifier = Modifier
            .matchParentSize()
            .clip(RoundedCornerShape(11.dp))
            .background(Lavender.copy(alpha = 0.22f))
            .border(2.dp, Lavender, RoundedCornerShape(11.dp)),
        )
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth(),
  ) {
    coverBox()
    if (displayMode == LibraryDisplayMode.STANDARD) {
      Spacer(Modifier.height(if (compact) 5.dp else 7.dp))
      Text(
        text = entry.title,
        modifier = Modifier.padding(horizontal = 2.dp),
        style = MaterialTheme.typography.bodyMedium.copy(
          fontSize = if (compact) 11.sp else 12.5.sp,
          lineHeight = if (compact) 14.sp else 16.sp,
        ),
        color = TextMain,
        fontWeight = FontWeight.Medium,
        minLines = 2,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = entry.subtitle.ifBlank { " " },
        modifier = Modifier.padding(horizontal = 2.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 9.sp else 11.sp),
        color = TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
