package com.finnuen.lemonary.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.theme.BlueDot
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkHigh
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextFaint
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted

// Image CDNs (and some site icon endpoints behind bot checks) reject the
// default OkHttp user agent with a 403. Coil requests carry a normal mobile
// browser user agent so site-owned icons load like they do in the WebView.
private const val IMAGE_USER_AGENT =
  "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private val COVER_FALLBACKS = listOf(
  Color(0xFF2B2A3D), Color(0xFF233240), Color(0xFF3A2A2F), Color(0xFF263A33),
  Color(0xFF38302A), Color(0xFF2D2A46),
)

private val SOURCE_AVATAR_PALETTE = listOf(
  Color(0xFF5B4B8A), Color(0xFF3F5D7A), Color(0xFF6A4E4E), Color(0xFF4C6B57),
  Color(0xFF6B5B3F), Color(0xFF4F4F78), Color(0xFF7A4D63), Color(0xFF39636A),
)

@Composable
fun TopHeader(
  title: String,
  count: Int? = null,
  modifier: Modifier = Modifier,
  syncDescription: String? = null,
  actions: @Composable RowScope.() -> Unit = {},
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .height(62.dp)
      .padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.headlineSmall,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (count != null) {
      Spacer(Modifier.width(10.dp))
      Surface(
        shape = CircleShape,
        color = InkHigh,
      ) {
        Text(
          text = count.toString(),
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
          style = MaterialTheme.typography.labelLarge,
          color = TextMuted,
        )
      }
    }
    if (syncDescription != null) {
      Spacer(Modifier.width(10.dp))
      SyncingPill(description = syncDescription)
    }
    Spacer(Modifier.weight(1f))
    Row(verticalAlignment = Alignment.CenterVertically, content = actions)
  }
}

/**
 * Compact header pill: the text stays "Syncing" (the active site is in the
 * accessibility description) while a bright segment travels around the pill's
 * outline so the border itself is the progress indicator.
 */
@Composable
fun SyncingPill(description: String, modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "syncing")
  val progress by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1100, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "syncingProgress",
  )
  Box(
    modifier = modifier
      .height(24.dp)
      .clearAndSetSemantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(Modifier.matchParentSize()) {
      val stroke = 1.25.dp.toPx()
      val inset = stroke / 2f
      val bodyWidth = (size.width - stroke).coerceAtLeast(0f)
      val bodyHeight = (size.height - stroke).coerceAtLeast(0f)
      val radius = bodyHeight / 2f
      val corner = CornerRadius(radius, radius)
      val topLeft = Offset(inset, inset)
      val body = Size(bodyWidth, bodyHeight)
      drawRoundRect(color = InkCard, topLeft = topLeft, size = body, cornerRadius = corner)
      drawRoundRect(
        color = Lavender.copy(alpha = 0.22f),
        topLeft = topLeft,
        size = body,
        cornerRadius = corner,
        style = Stroke(width = stroke),
      )
      if (bodyWidth <= 0f || bodyHeight <= 0f) return@Canvas
      val outline = Path().apply {
        addRoundRect(RoundRect(Rect(inset, inset, size.width - inset, size.height - inset), corner))
      }
      val measure = PathMeasure()
      measure.setPath(outline, false)
      val length = measure.length
      if (length <= 0f) return@Canvas
      val segment = length * 0.34f
      val start = (progress * length) % length
      val end = start + segment
      val lit = Path()
      if (end <= length) {
        measure.getSegment(start, end, lit, true)
      } else {
        measure.getSegment(start, length, lit, true)
        measure.getSegment(0f, end - length, lit, true)
      }
      drawPath(lit, color = Lavender, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
    Text(
      text = "Syncing",
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
      style = MaterialTheme.typography.labelSmall,
      color = Lavender,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
fun HeaderAction(
  icon: ImageVector,
  contentDescription: String,
  enabled: Boolean = true,
  tint: Color = TextMain,
  onClick: () -> Unit,
) {
  IconButton(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.size(42.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (enabled) tint else TextFaint,
      modifier = Modifier.size(23.dp),
    )
  }
}

@Composable
fun SearchField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  onClose: (() -> Unit)? = null,
  onSearch: (() -> Unit)? = null,
) {
  val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
  val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
  val closeKeyboard = {
    keyboard?.hide()
    focusManager.clearFocus()
  }
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp),
    shape = RoundedCornerShape(14.dp),
    color = InkCard,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.Search,
        contentDescription = null,
        tint = TextMuted,
        modifier = Modifier.size(19.dp),
      )
      Spacer(Modifier.width(8.dp))
      androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        modifier = Modifier.weight(1f).padding(vertical = 11.dp),
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextMain),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Lavender),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
          imeAction = androidx.compose.ui.text.input.ImeAction.Search,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
          onSearch = {
            closeKeyboard()
            onSearch?.invoke()
          },
        ),
        decorationBox = { inner ->
          Box(contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
              Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = TextFaint)
            }
            inner()
          }
        },
      )
      if (onSearch != null) {
        IconButton(onClick = {
          closeKeyboard()
          onSearch.invoke()
        }, modifier = Modifier.size(34.dp)) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "Search",
            tint = Lavender,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      if (onClose != null) {
        IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Clear search",
            tint = TextMuted,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
fun PillChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .clip(CircleShape)
      .clickable(onClick = onClick),
    shape = CircleShape,
    color = if (selected) Lavender else InkCard,
  ) {
    Text(
      text = label,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) OnLavender else TextMuted,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@Composable
fun SourceFilterRow(
  sources: List<Source>,
  selectedSourceId: Long?,
  onSelect: (Long?) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (sources.size < 2) return
  LazyRow(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    item(key = "all") {
      PillChip(label = "All sites", selected = selectedSourceId == null, onClick = { onSelect(null) })
    }
    items(sources, key = { it.id }) { source ->
      PillChip(label = source.name, selected = selectedSourceId == source.id, onClick = { onSelect(source.id) })
    }
  }
}

@Composable
fun SourceAvatar(name: String, size: Dp = 42.dp, modifier: Modifier = Modifier) {
  val color = SOURCE_AVATAR_PALETTE[(name.hashCode() and 0x7fffffff) % SOURCE_AVATAR_PALETTE.size]
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(size * 0.27f))
      .background(color),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
      color = Color.White,
      fontWeight = FontWeight.Bold,
      fontSize = (size.value * 0.42f).sp,
    )
  }
}

/**
 * Site icon fetched from the site itself. The icon fills the rounded canvas
 * edge to edge; a thin white outline is drawn around the canvas, not as padding
 * around the image. The letter tile is only the loading/failure fallback.
 */
@Composable
fun SourceIcon(
  name: String,
  iconUrl: String?,
  size: Dp,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var loaded by remember(iconUrl) { mutableStateOf(false) }
  val request = remember(context, iconUrl) {
    if (iconUrl.isNullOrBlank()) {
      null
    } else {
      ImageRequest.Builder(context)
        .data(iconUrl)
        .addHeader("User-Agent", IMAGE_USER_AGENT)
        .crossfade(true)
        .build()
    }
  }
  val shape = RoundedCornerShape(size * 0.27f)
  val outlineWidth = if (size >= 28.dp) 1.dp else 0.75.dp
  Box(
    modifier = modifier
      .size(size)
      .clip(shape)
      .background(InkCard),
  ) {
    if (!loaded) {
      SourceAvatar(name = name, size = size, modifier = Modifier.fillMaxSize())
    }
    if (request != null) {
      AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        onSuccess = { loaded = true },
        onError = { loaded = false },
      )
    }
    // Drawn last so the white hairline sits on top of the icon's own edge.
    Box(
      modifier = Modifier
        .matchParentSize()
        .border(outlineWidth, Color.White.copy(alpha = 0.9f), shape),
    )
  }
}

@Composable
fun CoverImage(
  url: String,
  title: String,
  modifier: Modifier = Modifier,
  shape: RoundedCornerShape = RoundedCornerShape(10.dp),
) {
  val context = LocalContext.current
  val seed = (title.hashCode() and 0x7fffffff)
  val base = COVER_FALLBACKS[seed % COVER_FALLBACKS.size]
  val request = remember(context, url) {
    if (url.isBlank()) {
      null
    } else {
      ImageRequest.Builder(context)
        .data(url)
        .addHeader("User-Agent", IMAGE_USER_AGENT)
        .crossfade(true)
        .build()
    }
  }
  Box(
    modifier = modifier
      .clip(shape)
      .background(Brush.verticalGradient(listOf(base, base.copy(alpha = 0.55f), Ink))),
  ) {
    Text(
      text = title.trim().take(24),
      modifier = Modifier
        .align(Alignment.Center)
        .padding(8.dp),
      color = Color.White.copy(alpha = 0.72f),
      fontWeight = FontWeight.SemiBold,
      fontSize = 12.sp,
      textAlign = TextAlign.Center,
      maxLines = 4,
      overflow = TextOverflow.Ellipsis,
    )
    if (request != null) {
      AsyncImage(
        model = request,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

@Composable
fun Dot(text: String? = null) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier = Modifier
        .size(7.dp)
        .clip(CircleShape)
        .background(BlueDot),
    )
    if (text != null) {
      Spacer(Modifier.width(7.dp))
      Text(text = text, style = MaterialTheme.typography.bodyMedium, color = TextMain)
    }
  }
}

@Composable
fun EmptyState(
  icon: ImageVector,
  title: String,
  body: String,
  modifier: Modifier = Modifier,
  buttonLabel: String? = null,
  onButton: (() -> Unit)? = null,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 36.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(76.dp)
        .clip(CircleShape)
        .background(InkCard),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = null, tint = Lavender, modifier = Modifier.size(34.dp))
    }
    Spacer(Modifier.height(20.dp))
    Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = TextMuted, textAlign = TextAlign.Center)
    if (buttonLabel != null && onButton != null) {
      Spacer(Modifier.height(22.dp))
      Button(
        onClick = onButton,
        colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 11.dp),
      ) {
        Text(buttonLabel, fontWeight = FontWeight.SemiBold, color = OnLavender)
      }
    }
  }
}

@Composable
fun NoticeCard(
  text: String,
  modifier: Modifier = Modifier,
  tone: Color = InkCard,
  contentColor: Color = TextMuted,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = tone,
  ) {
    Text(
      text = text,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
      style = MaterialTheme.typography.bodySmall,
      color = contentColor,
    )
  }
}

@Composable
fun ConfirmDialog(
  title: String,
  text: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = InkRaised,
    titleContentColor = TextMain,
    textContentColor = TextMuted,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = {
      TextButton(onClick = onConfirm) { Text(confirmLabel, color = com.finnuen.lemonary.ui.theme.ErrorRed) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) }
    },
  )
}

@Composable
fun SheetHandle() {
  Box(
    modifier = Modifier
      .padding(top = 10.dp, bottom = 6.dp)
      .width(38.dp)
      .height(4.dp)
      .clip(CircleShape)
      .background(InkOutline),
  )
}

@Composable
fun InitialsBox(text: String, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(InkHigh)
      .border(1.dp, InkOutline, RoundedCornerShape(8.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Text(text.take(1).uppercase(), color = Lavender, fontWeight = FontWeight.Bold, fontSize = 16.sp)
  }
}
