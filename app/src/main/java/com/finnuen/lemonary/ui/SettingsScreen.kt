package com.finnuen.lemonary.ui

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.finnuen.lemonary.R
import com.finnuen.lemonary.data.BackupKeyStore
import com.finnuen.lemonary.data.DnsSettings
import com.finnuen.lemonary.data.LibraryDisplayMode
import com.finnuen.lemonary.util.AppRestart
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.finnuen.lemonary.LemonaryUiState
import com.finnuen.lemonary.SyncUiState
import com.finnuen.lemonary.data.AppSettings
import com.finnuen.lemonary.data.LibrarySort
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.SuccessGreen
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.SyncInterval
import com.finnuen.lemonary.util.TimeText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
  state: LemonaryUiState,
  syncState: SyncUiState,
  settings: AppSettings,
  versionName: String,
  checkingUpdates: Boolean,
  blocklistUpdating: Boolean,
  blocklistCount: Int,
  backupBusy: Boolean,
  onOpenDuplicates: () -> Unit,
  onOpenSyncLog: () -> Unit,
  onSyncAll: () -> Unit,
  onCheckUpdates: () -> Unit,
  onSetBackgroundSync: (Boolean) -> Unit,
  onSetBackgroundMinutes: (Int) -> Unit,
  onSetAutoRetry: (Boolean) -> Unit,
  onSetAdBlock: (Boolean) -> Unit,
  onUpdateBlocklist: () -> Unit,
  onSetDnsProvider: (String) -> Unit,
  onAddCustomDns: (String) -> Unit,
  onClearBrowsingData: () -> Unit,
  onClearBrowsingCache: () -> Unit,
  onSetGrouping: (Boolean) -> Unit,
  onExportBackup: (Uri, String, Boolean) -> Unit,
  onImportBackup: (Uri) -> Unit,
  onSetAutoBackup: (Boolean) -> Unit,
  onAutoBackupFolder: (Uri) -> Unit,
  onSetIncludeBrowserData: (Boolean) -> Unit,
  onShowTourAgain: () -> Unit,
) {
  var intervalDialog by remember { mutableStateOf(false) }
  var clearBrowsingDialog by remember { mutableStateOf(false) }
  var dnsMenuOpen by remember { mutableStateOf(false) }
  var pendingDnsSelection by remember { mutableStateOf<String?>(null) }
  var customDnsDialog by remember { mutableStateOf(false) }
  var customDnsText by remember { mutableStateOf("") }
  var customDnsError by remember { mutableStateOf<String?>(null) }
  var exportPasswordDialog by remember { mutableStateOf(false) }
  var exportPw by remember { mutableStateOf("") }
  var exportPw2 by remember { mutableStateOf("") }
  var exportPwError by remember { mutableStateOf<String?>(null) }
  var exportIncludeBrowserData by remember { mutableStateOf(true) }
  var pendingExportPassword by remember { mutableStateOf<String?>(null) }
  var pendingExportIncludeBrowserData by remember { mutableStateOf(true) }
  var autoEnableDialog by remember { mutableStateOf(false) }
  var autoPw by remember { mutableStateOf("") }
  var autoPw2 by remember { mutableStateOf("") }
  var autoPwError by remember { mutableStateOf<String?>(null) }
  var autoIncludeBrowserData by remember { mutableStateOf(true) }
  var pendingBgEnable by remember { mutableStateOf(false) }
  var pendingAuthAction by remember { mutableStateOf<DeviceAuthAction?>(null) }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current
  val notifyGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

  val notifyPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (!granted) {
      Toast.makeText(context, "Allow notifications to get update alerts.", Toast.LENGTH_LONG).show()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME && pendingBgEnable) {
        if (Settings.canDrawOverlays(context)) {
          pendingBgEnable = false
          onSetBackgroundSync(true)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifyGranted) {
            notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val keyguardLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    val action = pendingAuthAction
    pendingAuthAction = null
    if (result.resultCode != Activity.RESULT_OK || action == null) return@rememberLauncherForActivityResult
    when (action) {
      DeviceAuthAction.CLEAR_BROWSING_DATA -> onClearBrowsingData()
      DeviceAuthAction.DISABLE_AUTO_BACKUP -> {
        BackupKeyStore.clear(context)
        onSetAutoBackup(false)
        Toast.makeText(context, "Auto-backup disabled.", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun requestDeviceAuth(action: DeviceAuthAction) {
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    if (keyguard == null || !keyguard.isDeviceSecure) {
      Toast.makeText(
        context,
        "Set a screen lock or password first to continue.",
        Toast.LENGTH_LONG,
      ).show()
      return
    }
    val description = when (action) {
      DeviceAuthAction.CLEAR_BROWSING_DATA -> "Confirm to clear browsing data"
      DeviceAuthAction.DISABLE_AUTO_BACKUP -> "Confirm to disable auto-backup"
    }
    val intent = keyguard.createConfirmDeviceCredentialIntent("Lemonary", description)
    if (intent == null) {
      Toast.makeText(context, "Screen lock confirmation is unavailable.", Toast.LENGTH_LONG).show()
      return
    }
    pendingAuthAction = action
    runCatching { keyguardLauncher.launch(intent) }.onFailure {
      pendingAuthAction = null
      Toast.makeText(context, "Couldn't open screen lock confirmation.", Toast.LENGTH_LONG).show()
    }
  }

  val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
    val pw = pendingExportPassword
    val include = pendingExportIncludeBrowserData
    pendingExportPassword = null
    if (uri != null && pw != null) onExportBackup(uri, pw, include)
  }
  val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) onImportBackup(uri)
  }
  val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    if (uri != null) onAutoBackupFolder(uri)
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 28.dp),
  ) {
    TopHeader(title = "Settings")
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
      SectionLabel("SYNC")
      val powerManager = context.getSystemService(PowerManager::class.java)
      val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
      ActionRow(
        icon = Icons.Rounded.SwapVert,
        title = "Battery optimization",
        subtitle = if (ignoringBattery) {
          "Lemonary is allowed to run background sync without battery restrictions."
        } else {
          "Allow Lemonary to run background sync more reliably. Android may otherwise delay it to save battery."
        },
        onClick = {
          runCatching {
            context.startActivity(
              Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
              ),
            )
          }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
          }
        },
      )
      Spacer(Modifier.height(8.dp))
      ActionRow(
        icon = Icons.Rounded.History,
        title = "Auto-update every",
        subtitle = when {
          !settings.backgroundSyncEnabled -> "Off — tap to enable background sync."
          !Settings.canDrawOverlays(context) -> "Needs Display over other apps permission so pages can render while Lemonary is closed. Tap to allow."
          settings.lastBackgroundSyncError != null -> "Last background run failed: ${settings.lastBackgroundSyncError}"
          settings.lastBackgroundSyncAt != null -> "Every ${SyncInterval.describe(settings.backgroundSyncMinutes)} · last run ${TimeText.relative(settings.lastBackgroundSyncAt)}. Notifications ${if (notifyGranted) "on" else "blocked in system settings"}."
          else -> "Every ${SyncInterval.describe(settings.backgroundSyncMinutes)} · Android may delay it slightly to save battery. Notifications ${if (notifyGranted) "on" else "blocked in system settings"}."
        },
        onClick = { intervalDialog = true },
      )
      Spacer(Modifier.height(8.dp))
      ActionRow(
        icon = Icons.Rounded.SwapVert,
        title = "Sync activity",
        subtitle = syncLogSummary(state),
        onClick = onOpenSyncLog,
      )

      Spacer(Modifier.height(20.dp))
      SectionLabel("LIBRARY")
      ActionRow(
        icon = Icons.Rounded.Layers,
        title = "Duplicate review",
        subtitle = if (state.duplicateGroups.isEmpty()) {
          "No series are grouped across sites"
        } else {
          "${state.duplicateGroups.size} grouped series across sites"
        },
        onClick = onOpenDuplicates,
      )
      Spacer(Modifier.height(8.dp))
      ActionRow(
        icon = Icons.Rounded.Sync,
        title = "Sync all sites",
        subtitle = when {
          syncState.isSyncing -> "Syncing ${syncState.title}"
          else -> state.lastSyncAt?.let { "Last synced ${TimeText.relative(it)}" } ?: "Nothing synced yet"
        },
        enabled = !syncState.isSyncing && state.sources.any { it.hasAnyFeed },
        trailingSpinner = syncState.isSyncing,
        onClick = onSyncAll,
      )
      Spacer(Modifier.height(8.dp))
      SwitchRow(
        title = "Group duplicates across sites",
        subtitle = "Show the same series from different sites as one Library card.",
        checked = settings.groupDuplicates,
        onCheckedChange = onSetGrouping,
      )
      Spacer(Modifier.height(8.dp))
      SwitchRow(
        title = "Auto-retry failed feeds",
        subtitle = "Retry a timed-out or failed page once automatically. Sign-in walls and empty pages are never retried.",
        checked = settings.autoRetryEnabled,
        onCheckedChange = onSetAutoRetry,
      )

      Spacer(Modifier.height(20.dp))
      SectionLabel("AD BLOCKING")
      SwitchRow(
        title = "Ad blocking",
        subtitle = "Blocks known ad/tracker subresources in the browser and hidden sync pages. Invisible click-hijack sheets are still removed.",
        checked = settings.adBlockEnabled,
        onCheckedChange = onSetAdBlock,
      )
      Spacer(Modifier.height(8.dp))
      val blocklistSubtitle = buildString {
        if (settings.blocklistUpdatedAt != null) append("Downloaded rules")
        else append("Rules not downloaded")
        append(" · $blocklistCount hosts")
        settings.blocklistUpdatedAt?.let { append(" · updated ${TimeText.relative(it)}") }
      }
      ActionRow(
        icon = Icons.Rounded.Shield,
        title = "Update blocklist",
        subtitle = blocklistSubtitle,
        enabled = !blocklistUpdating,
        trailingSpinner = blocklistUpdating,
        onClick = onUpdateBlocklist,
      )

      Spacer(Modifier.height(20.dp))
      SectionLabel("BROWSING")
      Box(Modifier.fillMaxWidth()) {
        ActionRow(
          icon = Icons.Rounded.Language,
          title = "DNS",
          subtitle = DnsSettings.label(settings.dnsProvider),
          onClick = { dnsMenuOpen = true },
        )
        DropdownMenu(
          expanded = dnsMenuOpen,
          onDismissRequest = { dnsMenuOpen = false },
          containerColor = InkRaised,
        ) {
          DnsSettings.presets.forEach { (key, label) ->
            val selected = settings.dnsProvider == key
            DropdownMenuItem(
              text = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    color = if (selected) Lavender else TextMain,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                  )
                  if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender, modifier = Modifier.size(18.dp))
                }
              },
              onClick = {
                dnsMenuOpen = false
                if (settings.dnsProvider != key) pendingDnsSelection = key
              },
            )
          }
          settings.customDnsServers.forEach { server ->
            val selection = DnsSettings.customSelection(server)
            val selected = settings.dnsProvider == selection
            DropdownMenuItem(
              text = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = server,
                    modifier = Modifier.weight(1f),
                    color = if (selected) Lavender else TextMain,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender, modifier = Modifier.size(18.dp))
                }
              },
              onClick = {
                dnsMenuOpen = false
                if (settings.dnsProvider != selection) pendingDnsSelection = selection
              },
            )
          }
          DropdownMenuItem(
            text = { Text("+ Custom DNS", color = Lavender, fontWeight = FontWeight.SemiBold) },
            onClick = {
              dnsMenuOpen = false
              customDnsText = ""
              customDnsError = null
              customDnsDialog = true
            },
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      ActionRow(
        icon = Icons.Rounded.DeleteSweep,
        title = "Clear browsing data",
        subtitle = "Sign out of all sites and clear cookies, site storage, cache and history. Requires screen unlock; you will need to sign in again on each site.",
        onClick = { clearBrowsingDialog = true },
      )
      Spacer(Modifier.height(8.dp))
      ActionRow(
        icon = Icons.Rounded.Delete,
        title = "Clear browsing cache",
        subtitle = "Clear WebView cache only. You stay signed in and your data stays.",
        onClick = onClearBrowsingCache,
      )

      Spacer(Modifier.height(20.dp))
      SectionLabel("BACKUP")
      ActionRow(
        icon = Icons.Rounded.UploadFile,
        title = "Export backup",
        subtitle = "Save an encrypted backup of sources, Library, Updates, History, groups, settings and blocklist, with optional cookies and saved logins",
        enabled = !backupBusy,
        trailingSpinner = backupBusy,
        onClick = {
          exportPw = ""
          exportPw2 = ""
          exportPwError = null
          exportIncludeBrowserData = settings.includeBrowserData
          exportPasswordDialog = true
        },
      )
      Spacer(Modifier.height(8.dp))
      ActionRow(
        icon = Icons.Rounded.Download,
        title = "Import backup",
        subtitle = "Decrypt a backup and Replace or Merge local data",
        enabled = !backupBusy,
        onClick = { importLauncher.launch(arrayOf("*/*")) },
      )
      Spacer(Modifier.height(8.dp))
      val dataLabel = if (settings.includeBrowserData) "browser data included" else "app data only"
      val backupSubtitle = when {
        !settings.autoBackupEnabled -> "Off — turning it on asks for a backup password and a folder"
        settings.lastAutoBackupError != null -> "Last backup failed: ${settings.lastAutoBackupError} · $dataLabel"
        settings.lastAutoBackupAt != null -> "On · ${settings.autoBackupFileName ?: "lemonary-backup.lmb"} · last backup ${TimeText.relative(settings.lastAutoBackupAt)} · $dataLabel"
        else -> "On · saving ${settings.autoBackupFileName ?: "lemonary-backup.lmb"} after changes · $dataLabel"
      }
      SwitchRow(
        title = "Auto-backup",
        subtitle = backupSubtitle,
        checked = settings.autoBackupEnabled,
        onCheckedChange = { enabled ->
          if (!enabled) {
            requestDeviceAuth(DeviceAuthAction.DISABLE_AUTO_BACKUP)
          } else {
            autoPw = ""
            autoPw2 = ""
            autoPwError = null
            autoIncludeBrowserData = settings.includeBrowserData
            autoEnableDialog = true
          }
        },
      )
      if (settings.autoBackupTreeUri != null && settings.autoBackupEnabled) {
        Spacer(Modifier.height(4.dp))
        TextButton(
          onClick = { folderLauncher.launch(null) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Change auto-backup folder", color = Lavender)
        }
      }
      Spacer(Modifier.height(6.dp))
      Text(
        text = "Backups are encrypted with your backup password. The Include browser data checkbox in the password dialog controls whether site cookies and saved logins are included; off keeps app data only. Forgetting password means the backup is unrecoverable.",
        modifier = Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
      )

      Spacer(Modifier.height(20.dp))
      SectionLabel("ABOUT")
      Surface(shape = RoundedCornerShape(18.dp), color = InkRaised) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
              painter = painterResource(id = R.drawable.ic_lemonary),
              contentDescription = null,
              modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              Text("Lemonary", style = MaterialTheme.typography.titleLarge)
              Text("Version $versionName", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
          }
          Spacer(Modifier.height(12.dp))
          Text(
            text = "A blank shelf for the manga and anime sites you already use. Add a site, sign in on its own page, link its Library, and let Lemonary collect your Library, Updates and History.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable(enabled = !checkingUpdates, onClick = onCheckUpdates)
              .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = Lavender, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
              Text("Check for updates", style = MaterialTheme.typography.titleSmall)
              Text(
                if (checkingUpdates) "Checking GitHub…" else "Current version $versionName",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
              )
            }
            if (checkingUpdates) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Lavender, strokeWidth = 2.dp)
            }
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onShowTourAgain)
              .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Lavender, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
              Text("Show welcome tour again", style = MaterialTheme.typography.titleSmall)
              Text("The three-page first-run guide", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted)
          }
        }
      }

      Spacer(Modifier.height(20.dp))
      SectionLabel("HOW IT WORKS")
      Surface(shape = RoundedCornerShape(18.dp), color = InkRaised) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          InfoLine("You sign in on the real site. Lemonary can optionally save the login you type, encrypted on this phone, to fill the form later; the site's own page keeps the session.")
          InfoLine("Only the Library link is required. Without a linked updates or history page, Lemonary builds Updates and History from Library chapter/episode progress changes.")
          InfoLine("Reading and watching happen in Lemonary's in-app browser, with the site's own reader or player. Nothing is downloaded or re-hosted.")
          InfoLine("Grouping duplicates only changes how the Library and Updates are drawn. It never unfollows, deletes or edits anything on a site.")
          InfoLine("Bundled StevenBlack hosts (MIT); full ad/tracker rules download separately from finnuen/lemonary-adblock and keep their own licenses.")
        }
      }
      Spacer(Modifier.height(16.dp))
      Text(
        text = "Lemonary does not provide, host or index manga. It only opens the sites you add.",
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
    }
  }

  pendingDnsSelection?.let { selection ->
    AlertDialog(
      onDismissRequest = { pendingDnsSelection = null },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Restart Lemonary?") },
      text = {
        Text(
          "Changing DNS requires restarting Lemonary. The browser and sync pages will use ${DnsSettings.label(selection)} after the app restarts.",
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onSetDnsProvider(selection)
            pendingDnsSelection = null
            AppRestart.restart(context)
          },
        ) { Text("Restart now", color = Lavender) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDnsSelection = null }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  if (customDnsDialog) {
    AlertDialog(
      onDismissRequest = { customDnsDialog = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Custom DNS") },
      text = {
        Column {
          OutlinedTextField(
            value = customDnsText,
            onValueChange = {
              customDnsText = it.take(200)
              customDnsError = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("IP, hostname, or https DoH URL") },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = InkCard,
              unfocusedContainerColor = InkCard,
              focusedBorderColor = Lavender,
              unfocusedBorderColor = InkOutline,
              cursorColor = Lavender,
              focusedLabelColor = Lavender,
              unfocusedLabelColor = TextMuted,
              focusedTextColor = TextMain,
              unfocusedTextColor = TextMain,
            ),
          )
          customDnsError?.let { error ->
            Spacer(Modifier.height(6.dp))
            Text(error, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val error = DnsSettings.validateCustom(customDnsText)
            if (error != null) {
              customDnsError = error
            } else if (settings.customDnsServers.any { DnsSettings.sameServer(it, customDnsText) }) {
              customDnsError = "That DNS server is already in the list."
            } else {
              onAddCustomDns(DnsSettings.normalizeCustom(customDnsText))
              customDnsDialog = false
              Toast.makeText(context, "Custom DNS added.", Toast.LENGTH_SHORT).show()
            }
          },
        ) { Text("Save", color = Lavender) }
      },
      dismissButton = {
        TextButton(onClick = { customDnsDialog = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  if (clearBrowsingDialog) {
    ConfirmDialog(
      title = "Clear browsing data?",
      text = "This signs you out of all websites and clears cookies, site storage, cache and history. You will need to sign in again on each site to sync. Library, Updates, History, groups, backups and blocklist stay. Screen unlock is required to continue.",
      confirmLabel = "Continue",
      onConfirm = {
        clearBrowsingDialog = false
        requestDeviceAuth(DeviceAuthAction.CLEAR_BROWSING_DATA)
      },
      onDismiss = { clearBrowsingDialog = false },
    )
  }

  if (exportPasswordDialog) {
    AlertDialog(
      onDismissRequest = { exportPasswordDialog = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Set backup password") },
      text = {
        Column {
          Text(
            "Forgetting password means the backup is unrecoverable",
            style = MaterialTheme.typography.labelMedium,
            color = ErrorRed,
            fontWeight = FontWeight.SemiBold,
          )
          if (exportIncludeBrowserData) {
            Spacer(Modifier.height(4.dp))
            Text(
              "Browser data (cookies and saved logins) is included and readable by anyone who knows this backup password.",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
          Spacer(Modifier.height(8.dp))
          BackupBrowserDataCheckbox(exportIncludeBrowserData) { exportIncludeBrowserData = it }
          Spacer(Modifier.height(8.dp))
          PasswordField(exportPw, { exportPw = it; exportPwError = null }, "Password")
          Spacer(Modifier.height(6.dp))
          PasswordField(exportPw2, { exportPw2 = it; exportPwError = null }, "Retype password")
          if (exportPwError != null) {
            Spacer(Modifier.height(6.dp))
            Text(exportPwError ?: "", style = MaterialTheme.typography.labelSmall, color = ErrorRed)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val err = validateBackupPassword(exportPw, exportPw2)
          if (err != null) {
            exportPwError = err
          } else {
            exportPasswordDialog = false
            pendingExportPassword = exportPw
            pendingExportIncludeBrowserData = exportIncludeBrowserData
            onSetIncludeBrowserData(exportIncludeBrowserData)
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            exportLauncher.launch("lemonary-backup-$stamp.lmb")
          }
        }) { Text("Export", color = Lavender, fontWeight = FontWeight.SemiBold) }
      },
      dismissButton = {
        TextButton(onClick = { exportPasswordDialog = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  if (autoEnableDialog) {
    AlertDialog(
      onDismissRequest = { autoEnableDialog = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Enable auto-backup") },
      text = {
        Column {
          Text(
            "Forgetting password means the backup is unrecoverable",
            style = MaterialTheme.typography.labelMedium,
            color = ErrorRed,
            fontWeight = FontWeight.SemiBold,
          )
          if (autoIncludeBrowserData) {
            Spacer(Modifier.height(4.dp))
            Text(
              "Browser data (cookies and saved logins) is included and readable by anyone who knows this backup password.",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
          Spacer(Modifier.height(8.dp))
          BackupBrowserDataCheckbox(autoIncludeBrowserData) { autoIncludeBrowserData = it }
          Spacer(Modifier.height(8.dp))
          Text(
            "Choose a backup password, then a folder in phone storage (for example Lemonary). Each time you enable auto-backup a new numbered backup file is created so older backups are not overwritten.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
          Spacer(Modifier.height(8.dp))
          PasswordField(autoPw, { autoPw = it; autoPwError = null }, "Password")
          Spacer(Modifier.height(6.dp))
          PasswordField(autoPw2, { autoPw2 = it; autoPwError = null }, "Retype password")
          if (autoPwError != null) {
            Spacer(Modifier.height(6.dp))
            Text(autoPwError ?: "", style = MaterialTheme.typography.labelSmall, color = ErrorRed)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val err = validateBackupPassword(autoPw, autoPw2)
          if (err != null) {
            autoPwError = err
          } else {
            val password = autoPw
            scope.launch {
              val ok = withContext(Dispatchers.Default) { BackupKeyStore.setPassword(context, password) }
              if (!ok) {
                autoPwError = "Couldn't store the backup password."
              } else {
                autoEnableDialog = false
                onSetIncludeBrowserData(autoIncludeBrowserData)
                if (settings.autoBackupTreeUri != null) {
                  onSetAutoBackup(true)
                } else {
                  folderLauncher.launch(null)
                }
              }
            }
          }
        }) { Text("Continue", color = Lavender, fontWeight = FontWeight.SemiBold) }
      },
      dismissButton = {
        TextButton(onClick = { autoEnableDialog = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  if (intervalDialog) {
    val (d0, h0) = SyncInterval.parts(settings.backgroundSyncMinutes)
    var days by remember { mutableStateOf(d0.toString()) }
    var hours by remember { mutableStateOf(h0.toString()) }
    var bgEnabled by remember { mutableStateOf(settings.backgroundSyncEnabled) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { intervalDialog = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Auto-update every") },
      text = {
        Column {
          SwitchRow(
            title = "Background sync",
            subtitle = "Checks complete sites automatically and notifies when new chapters or episodes appear.",
            checked = bgEnabled,
            onCheckedChange = { bgEnabled = it; error = null },
          )
          Spacer(Modifier.height(12.dp))
          Text(
            "Days and hours between background syncs, shown as DD:HH. Android may delay a run to save battery.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
          Spacer(Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(
              value = days,
              onValueChange = { days = it.filter(Char::isDigit).take(2); error = null },
              label = "Days",
              modifier = Modifier.weight(1f),
            )
            NumberField(
              value = hours,
              onValueChange = { hours = it.filter(Char::isDigit).take(2); error = null },
              label = "Hours",
              modifier = Modifier.weight(1f),
            )
          }
          if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error ?: "", style = MaterialTheme.typography.labelSmall, color = ErrorRed)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val d = days.toIntOrNull()
          val h = hours.toIntOrNull()
          val minutes = if (d == null || h == null) null else SyncInterval.fromDaysHours(d, h)
          if (minutes == null) {
            error = "Use days 0-${SyncInterval.MAX_DAYS} and hours 0-23, at least 1 hour total."
          } else {
            onSetBackgroundMinutes(minutes)
            intervalDialog = false
            if (bgEnabled) {
              if (!Settings.canDrawOverlays(context)) {
                pendingBgEnable = true
                Toast.makeText(
                  context,
                  "Allow Display over other apps, then return to Lemonary.",
                  Toast.LENGTH_LONG,
                ).show()
                runCatching {
                  context.startActivity(
                    Intent(
                      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                      Uri.parse("package:${context.packageName}"),
                    ),
                  )
                }
              } else {
                onSetBackgroundSync(true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifyGranted) {
                  notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              }
            } else {
              onSetBackgroundSync(false)
            }
          }
        }) { Text("Save", color = Lavender) }
      },
      dismissButton = {
        TextButton(onClick = { intervalDialog = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

}

private enum class DeviceAuthAction { CLEAR_BROWSING_DATA, DISABLE_AUTO_BACKUP }

private fun validateBackupPassword(pw: String, pw2: String): String? = when {
  pw.length < 8 -> "Password must be at least 8 characters."
  pw != pw2 -> "Passwords do not match."
  else -> null
}

@Composable
private fun BackupBrowserDataCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = null,
      colors = CheckboxDefaults.colors(
        checkedColor = Lavender,
        checkmarkColor = OnLavender,
        uncheckedColor = TextMuted,
      ),
    )
    Spacer(Modifier.width(8.dp))
    Text("Include browser data in backups", style = MaterialTheme.typography.bodyMedium, color = TextMain)
  }
}

@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    label = { Text(label) },
    visualTransformation = PasswordVisualTransformation(),
    shape = RoundedCornerShape(12.dp),
    colors = OutlinedTextFieldDefaults.colors(
      focusedContainerColor = InkCard,
      unfocusedContainerColor = InkCard,
      focusedBorderColor = Lavender,
      unfocusedBorderColor = InkOutline,
      cursorColor = Lavender,
      focusedLabelColor = Lavender,
      unfocusedLabelColor = TextMuted,
      focusedTextColor = TextMain,
      unfocusedTextColor = TextMain,
    ),
  )
}

private fun syncLogSummary(state: LemonaryUiState): String {
  val latest = state.syncLog.firstOrNull()
  return when {
    latest == null -> "No sync activity yet"
    latest.outcome == "error" -> "Latest: ${latest.sourceName} · ${latest.feed} · ${latest.message}"
    latest.outcome == "signin" -> "Latest: ${latest.sourceName} needs sign in"
    else -> "Latest: ${latest.sourceName} · ${latest.feed} · ${latest.message}"
  }
}

@Composable
private fun NumberField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    label = { Text(label) },
    singleLine = true,
    shape = RoundedCornerShape(12.dp),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    colors = OutlinedTextFieldDefaults.colors(
      focusedContainerColor = InkCard,
      unfocusedContainerColor = InkCard,
      focusedBorderColor = Lavender,
      unfocusedBorderColor = InkOutline,
      cursorColor = Lavender,
      focusedLabelColor = Lavender,
      unfocusedLabelColor = TextMuted,
      focusedTextColor = TextMain,
      unfocusedTextColor = TextMain,
    ),
  )
}

@Composable
private fun <T> ChoiceDialog(
  title: String,
  options: List<T>,
  selected: T,
  label: (T) -> String,
  onPick: (T) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = InkRaised,
    titleContentColor = TextMain,
    textContentColor = TextMuted,
    title = { Text(title) },
    text = {
      Column {
        options.forEach { option ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable { onPick(option) }
              .padding(horizontal = 6.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = label(option),
              modifier = Modifier.weight(1f),
              color = if (option == selected) Lavender else TextMain,
              fontWeight = if (option == selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (option == selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender)
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) }
    },
  )
}

@Composable
private fun SwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Surface(shape = RoundedCornerShape(18.dp), color = InkRaised) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 14.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextMain)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (title == "Auto-backup" && subtitle.startsWith("Last backup failed")) ErrorRed else TextMuted,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(10.dp))
      Switch(
        checked = checked,
        onCheckedChange = null,
        colors = SwitchDefaults.colors(
          checkedThumbColor = OnLavender,
          checkedTrackColor = Lavender,
          uncheckedThumbColor = TextMuted,
          uncheckedTrackColor = InkCard,
          uncheckedBorderColor = InkOutline,
        ),
      )
    }
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp),
    style = MaterialTheme.typography.labelSmall,
    color = TextMuted,
    fontWeight = FontWeight.SemiBold,
  )
}

@Composable
private fun InfoLine(text: String) {
  Row(verticalAlignment = Alignment.Top) {
    Box(
      modifier = Modifier
        .padding(top = 6.dp)
        .size(5.dp)
        .clip(CircleShape)
        .then(Modifier),
    ) {
      Surface(shape = CircleShape, color = Lavender, modifier = Modifier.fillMaxSize()) {}
    }
    Spacer(Modifier.width(10.dp))
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = TextMuted)
  }
}

@Composable
private fun ActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  trailingSpinner: Boolean = false,
) {
  Surface(shape = RoundedCornerShape(18.dp), color = InkRaised) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .then(Modifier),
        contentAlignment = Alignment.Center,
      ) {
        Surface(shape = RoundedCornerShape(12.dp), color = InkCard, modifier = Modifier.fillMaxSize()) {}
        Icon(icon, contentDescription = null, tint = if (enabled) Lavender else TextMuted, modifier = Modifier.size(21.dp))
      }
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) TextMain else TextMuted)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      if (trailingSpinner) {
        CircularProgressIndicator(modifier = Modifier.size(17.dp), color = Lavender, strokeWidth = 2.dp)
      } else if (enabled) {
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
      }
    }
  }
}

@Composable
fun DuplicateReviewScreen(
  state: LemonaryUiState,
  onBack: () -> Unit,
  onIgnoreGroup: (SeriesGroup) -> Unit,
  onOpenEntry: (sourceId: Long, url: String) -> Unit,
) {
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
      Text("Duplicates", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
      if (state.duplicateGroups.isNotEmpty()) {
        Surface(shape = CircleShape, color = com.finnuen.lemonary.ui.theme.InkHigh) {
          Text(
            state.duplicateGroups.size.toString(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelLarge,
            color = TextMuted,
          )
        }
      }
    }
    if (state.duplicateGroups.isEmpty()) {
      EmptyState(
        icon = Icons.Rounded.CheckCircle,
        title = "No possible duplicates",
        body = "When the same series is pulled from two or more sites, it appears here as one group. You can review each group and split any that are wrong.",
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "intro") {
          Text(
            text = "These entries come from different sites and look like the same series. Grouped entries share one Library card. If a match is wrong, split the group; the entries stay separate.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
          )
        }
        items(state.duplicateGroups, key = { it.key }) { group ->
          DuplicateGroupCard(group = group, onIgnore = { onIgnoreGroup(group) }, onOpenEntry = onOpenEntry)
        }
      }
    }
  }
}

@Composable
private fun DuplicateGroupCard(
  group: SeriesGroup,
  onIgnore: () -> Unit,
  onOpenEntry: (sourceId: Long, url: String) -> Unit,
) {
  Surface(shape = RoundedCornerShape(18.dp), color = InkRaised) {
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Lavender, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text = "${group.entries.size} sites",
          style = MaterialTheme.typography.labelMedium,
          color = Lavender,
          fontWeight = FontWeight.SemiBold,
        )
      }
      Spacer(Modifier.height(4.dp))
      Text(group.primary.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
      Spacer(Modifier.height(10.dp))
      group.entries.forEachIndexed { index, entry ->
        if (index > 0) Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onOpenEntry(entry.sourceId, entry.url) }
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CoverImage(
            url = entry.cover,
            title = entry.title,
            modifier = Modifier.size(width = 38.dp, height = 52.dp),
            shape = RoundedCornerShape(7.dp),
          )
          Spacer(Modifier.width(10.dp))
          Column(Modifier.weight(1f)) {
            Text(entry.sourceName, style = MaterialTheme.typography.labelSmall, color = Lavender, fontWeight = FontWeight.SemiBold)
            Text(entry.title, style = MaterialTheme.typography.bodyMedium, color = TextMain, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.subtitle.isNotBlank()) {
              Text(entry.subtitle, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onIgnore) {
          Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(17.dp))
          Spacer(Modifier.width(6.dp))
          Text("Not duplicates", color = ErrorRed)
        }
      }
    }
  }
}
