package com.finnuen.lemonary.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.finnuen.lemonary.LemonaryUiState
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.SyncLogEntry
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.SuccessGreen
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.ui.theme.WarningAmber
import com.finnuen.lemonary.util.TimeText

@Composable
fun SyncLogScreen(state: LemonaryUiState, onBack: () -> Unit) {
  Column(Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .height(62.dp)
        .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextMain)
      }
      Spacer(Modifier.width(4.dp))
      Text("Sync activity", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
    }
    if (state.syncLog.isEmpty()) {
      EmptyState(
        icon = Icons.Rounded.History,
        title = "No sync activity yet",
        body = "Each sync records what happened for every linked page: entries read, an empty page, a sign-in wall, or a failed read and retry.",
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
      ) {
        items(state.syncLog, key = { it.id }) { entry ->
          SyncLogRow(entry)
        }
      }
    }
  }
}

@Composable
private fun SyncLogRow(entry: SyncLogEntry) {
  val color = when (entry.outcome) {
    "error" -> ErrorRed
    "signin" -> WarningAmber
    "ok" -> SuccessGreen
    else -> TextMuted
  }
  val feed = FeedKind.entries.firstOrNull { it.key == entry.feed }?.label ?: entry.feed
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = TimeText.clock(entry.at),
      modifier = Modifier.width(58.dp),
      style = MaterialTheme.typography.labelSmall,
      color = TextMuted,
    )
    Spacer(Modifier.width(6.dp))
    Column(Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = entry.sourceName,
          style = MaterialTheme.typography.titleSmall,
          color = TextMain,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        Text(
          text = " · $feed",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          maxLines = 1,
        )
      }
      Spacer(Modifier.height(1.dp))
      Text(
        text = entry.message,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        fontWeight = if (entry.outcome == "error" || entry.outcome == "signin") FontWeight.SemiBold else FontWeight.Normal,
      )
    }
    Spacer(Modifier.width(8.dp))
    Text(
      text = TimeText.relative(entry.at),
      style = MaterialTheme.typography.labelSmall,
      color = TextMuted,
    )
  }
}
