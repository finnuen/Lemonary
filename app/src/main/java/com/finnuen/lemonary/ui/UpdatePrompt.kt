package com.finnuen.lemonary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.finnuen.lemonary.LemonaryUpdateState
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted

/**
 * The update window: the release's own notes in a tall scroll, then four
 * full-width actions, matching Lemon MTL.
 *
 * "Ignore this update" remembers the tag, so the next launch stays quiet until
 * a newer release exists; "Remind me later" only closes this one.
 */
@Composable
fun UpdatePrompt(
  update: LemonaryUpdateState,
  currentVersion: String,
  onIgnore: () -> Unit,
  onOpenPage: () -> Unit,
  onInstall: () -> Unit,
  onLater: () -> Unit,
) {
  val available = update.available ?: return
  val notesScroll = rememberScrollState()
  val progress = update.downloadProgress
  val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
  Dialog(
    onDismissRequest = onLater,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .heightIn(max = maxHeight),
      shape = RoundedCornerShape(20.dp),
      color = InkRaised,
    ) {
      Column(Modifier.padding(20.dp)) {
        Text(
          "Version ${available.latest} is available",
          style = MaterialTheme.typography.headlineSmall,
          color = TextMain,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          "You have version $currentVersion.",
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
        Spacer(Modifier.height(12.dp))
        Column(
          Modifier
            .weight(1f, fill = false)
            .fillMaxWidth()
            .padding(start = 2.dp)
            .verticalScroll(notesScroll),
        ) {
          if (available.notes.isBlank()) {
            Text(
              "Release notes could not be loaded. Open the release page to read the notes.",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          } else {
            ReleaseNotes(available.notes, skipParagraphs = true)
          }
          Spacer(Modifier.height(8.dp))
        }
        if (progress != null) {
          Spacer(Modifier.height(10.dp))
          LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Lavender,
            trackColor = InkOutline,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            "Downloading the update… ${(progress * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
        update.notice?.let {
          Spacer(Modifier.height(6.dp))
          Text(it, style = MaterialTheme.typography.labelSmall, color = ErrorRed)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          UpdateOutlineButton(
            text = "Ignore this update",
            enabled = progress == null,
            onClick = onIgnore,
          )
          UpdateOutlineButton(
            text = "Remind me later",
            enabled = progress == null,
            onClick = onLater,
          )
          UpdateOutlineButton(
            text = "Download on GitHub",
            enabled = progress == null,
            onClick = onOpenPage,
          )
          Button(
            onClick = onInstall,
            enabled = progress == null,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = Lavender,
              contentColor = OnLavender,
              disabledContainerColor = InkOutline,
              disabledContentColor = TextMuted,
            ),
          ) {
            Text(
              text = if (update.downloaded) "Update downloaded, install now" else "Download and install now",
              fontWeight = FontWeight.Bold,
              color = if (progress == null) OnLavender else TextMuted,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun UpdateOutlineButton(text: String, enabled: Boolean, onClick: () -> Unit) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.fillMaxWidth().height(48.dp),
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, if (enabled) InkOutline else InkOutline.copy(alpha = 0.5f)),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextMain),
  ) {
    Text(text, color = if (enabled) TextMain else TextMuted)
  }
}
