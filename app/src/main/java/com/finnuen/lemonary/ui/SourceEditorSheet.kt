package com.finnuen.lemonary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.data.SourceDraft
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.LavenderSoft
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.UrlTools

private data class SourceFormErrors(
  val home: String? = null,
  val library: String? = null,
) {
  val hasAny: Boolean get() = home != null || library != null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceEditorSheet(
  editing: Source?,
  onDismiss: () -> Unit,
  onSave: (SourceDraft) -> Unit,
  onDelete: ((Source) -> Unit)? = null,
  savedLogin: com.finnuen.lemonary.data.SavedLoginSummary? = null,
  onClearSavedLogin: (() -> Unit)? = null,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var name by remember { mutableStateOf(editing?.name.orEmpty()) }
  var home by remember { mutableStateOf(editing?.homeUrl.orEmpty()) }
  var library by remember { mutableStateOf(editing?.libraryUrl.orEmpty()) }
  var category by remember { mutableStateOf(editing?.mediaType ?: MediaType.MANGA) }
  var errors by remember { mutableStateOf(SourceFormErrors()) }

  fun save() {
    val homeUrl = UrlTools.normalizeInput(home)
    if (homeUrl == null) {
      errors = SourceFormErrors(home = "Enter a valid web link, for example https://example.com/")
      return
    }
    val libraryUrl: String?
    val libraryError: String?
    if (editing == null || library.isBlank()) {
      libraryUrl = null
      libraryError = null
    } else {
      val normalized = UrlTools.normalizeInput(library, base = homeUrl)
      if (normalized == null) {
        libraryUrl = null
        libraryError = "Enter a valid link for library, or clear it."
      } else {
        libraryUrl = normalized
        libraryError = null
      }
    }
    if (libraryError != null) {
      errors = SourceFormErrors(library = libraryError)
      return
    }
    val finalName = name.trim().ifBlank { UrlTools.nameFromHost(homeUrl) }
    // Updates and History inputs were removed; keep any links already stored
    // on the source so editing other fields does not silently drop them.
    val preservedUpdates = editing?.updatesUrl
    val preservedHistory = editing?.historyUrl
    onSave(
      SourceDraft(
        name = finalName.take(60),
        homeUrl = homeUrl,
        libraryUrl = libraryUrl,
        updatesUrl = preservedUpdates,
        historyUrl = preservedHistory,
        isAnime = category == MediaType.ANIME,
        isNovel = category == MediaType.NOVEL,
        updatesSkipped = preservedUpdates == null,
      ),
    )
  }

  val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = InkRaised,
    dragHandle = { SheetHandle() },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = maxSheetHeight)
        .imePadding()
        .navigationBarsPadding(),
    ) {
      Column(
        modifier = Modifier
          .weight(1f, fill = false)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
      ) {
        Text(
          text = if (editing == null) "Add site" else "Edit site",
          style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = if (editing == null) {
            "Enter the site's name and main page. Tapping Add site opens the site: sign in, open your Library / followed page, then tap Add as library link. Updates and History are built from your Library automatically."
          } else {
            "Library is the only link needed. Updates and History are built from Library progress changes."
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
        Spacer(Modifier.height(14.dp))

        UrlField(
          value = name,
          onValueChange = { name = it.take(60) },
          label = "Name",
          placeholder = "Optional — taken from the link when empty",
          error = null,
          keyboardType = KeyboardType.Text,
          imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(10.dp))
        UrlField(
          value = home,
          onValueChange = { home = it; errors = errors.copy(home = null) },
          label = "Main page *",
          placeholder = "https://example.com/",
          error = errors.home,
          keyboardType = KeyboardType.Uri,
          imeAction = ImeAction.Next,
          clearable = true,
        )
        if (editing != null) {
          Spacer(Modifier.height(16.dp))
          Text(
            text = "LIST PAGES",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(8.dp))
          UrlField(
            value = library,
            onValueChange = { library = it; errors = errors.copy(library = null) },
            label = "Library or followed titles",
            placeholder = "https://example.com/user/followed",
            error = errors.library,
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
            clearable = true,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = "Update and history is based on library",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
          Spacer(Modifier.height(14.dp))
        } else {
          Spacer(Modifier.height(12.dp))
        }

        Text(
          text = "CATEGORY",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MediaType.entries.forEach { type ->
            val selected = category == type
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) LavenderSoft else InkCard,
              border = BorderStroke(1.dp, if (selected) Lavender else InkOutline),
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .selectable(
                  selected = selected,
                  role = Role.RadioButton,
                  onClick = { category = type },
                ),
            ) {
              Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(
                  text = type.label,
                  style = MaterialTheme.typography.labelLarge,
                  color = if (selected) Lavender else TextMain,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
              }
            }
          }
        }
        Spacer(Modifier.height(14.dp))

        if (editing != null) {
          Text(
            text = "SAVED LOGIN",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(6.dp))
          Surface(shape = RoundedCornerShape(14.dp), color = InkCard, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
              if (savedLogin != null) {
                Text(savedLogin.username, style = MaterialTheme.typography.bodyMedium, color = TextMain)
                Text(
                  "Password saved and encrypted on this phone",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                )
                if (onClearSavedLogin != null) {
                  TextButton(
                    onClick = onClearSavedLogin,
                    modifier = Modifier.padding(top = 2.dp),
                  ) {
                    Text("Clear saved login", color = ErrorRed, style = MaterialTheme.typography.labelMedium)
                  }
                }
              } else {
                Text(
                  "No saved login. Sign in on the site in Lemonary and accept the Save login prompt.",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                )
              }
              Text(
                "Use Fill saved login in the browser menu to fill the site's login fields. Included in encrypted backups when Include browser data in backups is on.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 4.dp),
              )
            }
          }
          Spacer(Modifier.height(14.dp))
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (editing == null) {
          Button(
            onClick = { save() },
            modifier = Modifier.weight(1f).height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
          ) {
            Text("Add site", fontWeight = FontWeight.Bold, color = OnLavender)
          }
        } else {
          Button(
            onClick = { save() },
            modifier = Modifier.weight(1f).height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
          ) {
            Text("Save changes", fontWeight = FontWeight.Bold, color = OnLavender)
          }
          if (onDelete != null) {
            OutlinedButton(
              onClick = { onDelete(editing) },
              modifier = Modifier.weight(1f).height(50.dp),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, ErrorRed),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
            ) {
              Text("Remove site", color = ErrorRed, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun UrlField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  placeholder: String,
  error: String?,
  keyboardType: KeyboardType,
  imeAction: ImeAction,
  clearable: Boolean = false,
  enabled: Boolean = true,
) {
  Column(Modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      modifier = Modifier.fillMaxWidth(),
      enabled = enabled,
      label = { Text(label) },
      placeholder = { Text(placeholder, color = com.finnuen.lemonary.ui.theme.TextFaint) },
      trailingIcon = if (clearable && enabled && value.isNotEmpty()) {
        {
          IconButton(onClick = { onValueChange("") }) {
            Icon(Icons.Rounded.Close, contentDescription = "Clear $label", tint = TextMuted)
          }
        }
      } else {
        null
      },
      isError = error != null,
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = InkCard,
        unfocusedContainerColor = InkCard,
        focusedBorderColor = Lavender,
        unfocusedBorderColor = InkOutline,
        errorBorderColor = ErrorRed,
        cursorColor = Lavender,
        focusedLabelColor = Lavender,
        unfocusedLabelColor = TextMuted,
        focusedTextColor = TextMain,
        unfocusedTextColor = TextMain,
        errorTextColor = TextMain,
      ),
    )
    if (error != null) {
      Spacer(Modifier.height(4.dp))
      Text(text = error, style = MaterialTheme.typography.labelSmall, color = ErrorRed)
    }
  }
}
