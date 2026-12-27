package com.finnuen.lemonary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted

private data class TourPage(val icon: ImageVector, val title: String, val body: String)

private val PAGES = listOf(
  TourPage(
    icon = Icons.Rounded.Explore,
    title = "Add a site",
    body = "Tap + on Browse and enter the site's name and main page. Lemonary saves it and opens the real site in its built-in browser.",
  ),
  TourPage(
    icon = Icons.Rounded.AddLink,
    title = "Sign in and link your Library",
    body = "Sign in on the site's own page, open your Library / followed page, then tap Add as library link in the setup bar. Updates and History are built from Library progress automatically — no extra links needed.",
  ),
  TourPage(
    icon = Icons.Rounded.AutoStories,
    title = "Read, watch and manage",
    body = "Open titles in the browser. Pull down to refresh, tap the 3-line button in Library to sort, filter or change columns, and find sync, backup, ad-block and background sync in Settings.",
  ),
)

@Composable
fun WelcomeTour(onDone: () -> Unit) {
  var page by remember { mutableIntStateOf(0) }
  val item = PAGES[page]
  Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDone) {
          Text("Skip", color = TextMuted)
        }
      }
      Spacer(Modifier.weight(1f))
      Box(
        modifier = Modifier
          .align(Alignment.CenterHorizontally)
          .size(96.dp)
          .clip(CircleShape)
          .background(InkRaised),
        contentAlignment = Alignment.Center,
      ) {
        Icon(item.icon, contentDescription = null, tint = Lavender, modifier = Modifier.size(46.dp))
      }
      Spacer(Modifier.height(28.dp))
      Text(
        text = item.title,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineMedium,
        color = TextMain,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(12.dp))
      Text(
        text = item.body,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge,
        color = TextMuted,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.weight(1f))
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
        horizontalArrangement = Arrangement.Center,
      ) {
        PAGES.indices.forEach { index ->
          Box(
            modifier = Modifier
              .padding(horizontal = 4.dp)
              .size(if (index == page) 9.dp else 7.dp)
              .clip(CircleShape)
              .background(if (index == page) Lavender else InkRaised),
          )
        }
      }
      Button(
        onClick = {
          if (page < PAGES.lastIndex) page++ else onDone()
        },
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
      ) {
        Text(
          text = if (page < PAGES.lastIndex) "Next" else "Get started",
          fontWeight = FontWeight.Bold,
        )
      }
      if (page > 0) {
        TextButton(
          onClick = { page-- },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Back", color = Lavender)
        }
      } else {
        Spacer(Modifier.height(48.dp))
      }
    }
  }
}
