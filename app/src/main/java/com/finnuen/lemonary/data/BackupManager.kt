package com.finnuen.lemonary.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.CookieManager
import java.io.File

/** JSON backup of all local user data, settings, sessions and blocklist files. */
object BackupManager {
  const val AUTO_FILE_NAME = "lemonary-backup.lmb"
  const val LEGACY_FILE_NAME = "lemonary-backup.json"
  const val CURRENT_SCHEMA = BackupCodec.CURRENT_SCHEMA

  fun encode(file: BackupFile): String = BackupCodec.encode(file)

  fun decode(text: String): BackupFile? = BackupCodec.decode(text)

  fun build(
    repo: AppRepository,
    settingsStore: SettingsStore,
    versionName: String,
    sessions: List<BackupSession> = emptyList(),
    blocklistFiles: List<BackupFileEntry> = emptyList(),
    savedLogins: List<BackupSavedLogin> = emptyList(),
    includeBrowserData: Boolean? = null,
  ): BackupFile {
    val s = settingsStore.settings.value
    val browserData = includeBrowserData ?: s.includeBrowserData
    return BackupFile(
      schema = CURRENT_SCHEMA,
      appVersion = versionName,
      exportedAt = System.currentTimeMillis(),
      settings = BackupSettings(
        groupDuplicates = s.groupDuplicates,
        libraryColumns = s.libraryColumns,
        librarySort = s.librarySort.key,
        librarySortDescending = s.librarySortDescending,
        libraryMediaSeparation = s.libraryMediaSeparation.key,
        libraryDisplayMode = s.libraryDisplayMode.key,
        hideThumbnailIndicator = s.hideThumbnailIndicator,
        detailedRunningTitle = s.detailedRunningTitle,
        detailedTitleOnly = s.detailedTitleOnly,
        libraryFilter = s.libraryFilter.key,
        hideFinished = s.hideFinished,
        excludedAllSites = s.excludedAllSites.toList(),
        excludedAnimeSites = s.excludedAnimeSites.toList(),
        excludedMangaSites = s.excludedMangaSites.toList(),
        adBlockEnabled = s.adBlockEnabled,
        backgroundSyncEnabled = s.backgroundSyncEnabled,
        backgroundSyncMinutes = s.backgroundSyncMinutes,
        notifyUpdates = s.notifyUpdates,
        autoRetryEnabled = s.autoRetryEnabled,
        onboardingDone = s.onboardingDone,
        autoBackupEnabled = s.autoBackupEnabled,
        autoBackupTreeUri = s.autoBackupTreeUri,
        includeBrowserData = browserData,
        ignoredUpdate = s.ignoredUpdate,
        lastUpdateCheck = settingsStore.lastUpdateCheck(),
      ),
      sources = repo.exportSources(),
      library = repo.exportLibrary(),
      updates = repo.exportUpdates(),
      history = repo.exportHistory(),
      ignoredPairs = repo.exportIgnoredPairs(),
      syncLog = repo.exportSyncLog(),
      libraryGroups = repo.exportLibraryGroups(),
      libraryGroupItems = repo.exportLibraryGroupItems(),
      sessions = sessions,
      blocklistFiles = blocklistFiles,
      savedLogins = savedLogins,
    )
  }

  fun collectSessions(repo: AppRepository): List<BackupSession> {
    val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return emptyList()
    val urls = LinkedHashSet<String>()
    for (source in repo.exportSources()) {
      listOfNotNull(source.homeUrl, source.libraryUrl, source.updatesUrl, source.historyUrl)
        .map { it.trim() }
        .filter { it.startsWith("http://") || it.startsWith("https://") }
        .forEach { url ->
          urls.add(url)
          runCatching { Uri.parse(url) }.getOrNull()?.let { uri ->
            val scheme = uri.scheme ?: "https"
            val host = uri.host
            if (!host.isNullOrBlank()) urls.add("$scheme://$host/")
          }
        }
    }
    val out = mutableListOf<BackupSession>()
    for (url in urls) {
      val cookie = runCatching { cookieManager.getCookie(url) }.getOrNull().orEmpty()
      if (cookie.isNotBlank()) out.add(BackupSession(url, cookie))
    }
    return out
  }

  fun applySessions(context: Context, sessions: List<BackupSession>) {
    if (sessions.isEmpty()) return
    runCatching {
      val manager = CookieManager.getInstance()
      manager.setAcceptCookie(true)
      for (session in sessions) {
        val url = session.url.trim()
        val cookie = session.cookie.trim()
        if (url.isNotEmpty() && cookie.isNotEmpty()) manager.setCookie(url, cookie)
      }
      manager.flush()
    }
  }

  private val BLOCKLIST_FILES = listOf(
    "blocklist_hosts.txt",
    "adblock_hosts.txt",
    "adblock_allow_hosts.txt",
    "adblock_host_paths.txt",
    "adblock_urls.txt",
    "adblock_rules.txt",
    "adblock_exceptions.txt",
    "adblock_regex.txt",
    "adblock_regex_exceptions.txt",
    "adblock_cosmetic.txt",
    "adblock_cosmetic_domains.txt",
    "adblock_cosmetic_exceptions.txt",
    "adblock_scriptlets.txt",
    "adblock_domain_flags.txt",
    "adblock_compiled.ok",
  )

  fun collectBlocklistFiles(context: Context): List<BackupFileEntry> {
    val dir = context.applicationContext.filesDir
    if (!File(dir, "adblock_compiled.ok").isFile) return emptyList()
    return BLOCKLIST_FILES.mapNotNull { name ->
      val file = File(dir, name)
      if (!file.isFile) return@mapNotNull null
      runCatching { BackupFileEntry(name, file.readText()) }.getOrNull()
    }
  }

  fun restoreBlocklistFiles(context: Context, files: List<BackupFileEntry>) {
    if (files.isEmpty()) return
    runCatching {
      val dir = context.applicationContext.filesDir
      for (entry in files) {
        if (entry.name !in BLOCKLIST_FILES) continue
        val temp = File(dir, "${entry.name}.restore")
        temp.writeText(entry.content)
        val target = File(dir, entry.name)
        if (!temp.renameTo(target)) {
          target.writeText(entry.content)
          temp.delete()
        }
      }
      com.finnuen.lemonary.util.AdBlocker.reload()
    }
  }

  fun restore(context: Context, repo: AppRepository, settingsStore: SettingsStore, file: BackupFile) {
    repo.replaceAll(file)
    applySessions(context, file.sessions)
    restoreBlocklistFiles(context, file.blocklistFiles)
    val s = file.settings
    val restoredSort = LibrarySort.fromKey(s.librarySort)
    settingsStore.update {
      it.copy(
        groupDuplicates = s.groupDuplicates,
        libraryColumns = s.libraryColumns.coerceIn(2, 4),
        librarySort = restoredSort,
        librarySortDescending = s.librarySortDescending ?: restoredSort.defaultDescending,
        libraryMediaSeparation = LibraryMediaSeparation.fromKey(s.libraryMediaSeparation),
        libraryDisplayMode = LibraryDisplayMode.fromKey(s.libraryDisplayMode),
        hideThumbnailIndicator = s.hideThumbnailIndicator,
        detailedRunningTitle = s.detailedRunningTitle,
        detailedTitleOnly = s.detailedTitleOnly,
        libraryFilter = LibraryMediaFilter.fromKey(s.libraryFilter),
        hideFinished = s.hideFinished,
        excludedAllSites = s.excludedAllSites.toSet(),
        excludedAnimeSites = s.excludedAnimeSites.toSet(),
        excludedMangaSites = s.excludedMangaSites.toSet(),
        excludedNovelSites = s.excludedNovelSites.toSet(),
        adBlockEnabled = s.adBlockEnabled,
        backgroundSyncEnabled = s.backgroundSyncEnabled,
        backgroundSyncMinutes = s.backgroundSyncMinutes.coerceAtLeast(60),
        notifyUpdates = s.notifyUpdates,
        autoRetryEnabled = s.autoRetryEnabled,
        onboardingDone = s.onboardingDone,
        autoBackupEnabled = s.autoBackupEnabled,
        autoBackupTreeUri = s.autoBackupTreeUri,
        includeBrowserData = s.includeBrowserData,
        ignoredUpdate = s.ignoredUpdate,
      )
    }
    settingsStore.setLastUpdateCheck(s.lastUpdateCheck)
  }

  fun merge(context: Context, repo: AppRepository, file: BackupFile) {
    repo.mergeAll(file)
    applySessions(context, file.sessions)
    restoreBlocklistFiles(context, file.blocklistFiles)
  }

  fun writeText(context: Context, uri: Uri, text: String): Boolean = runCatching {
    val resolver = context.contentResolver
    val stream = resolver.openOutputStream(uri, "wt") ?: resolver.openOutputStream(uri, "w")
    stream?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) }
    stream != null
  }.getOrDefault(false)

  fun writeBytes(context: Context, uri: Uri, bytes: ByteArray): Boolean = runCatching {
    val resolver = context.contentResolver
    val stream = resolver.openOutputStream(uri, "wt") ?: resolver.openOutputStream(uri, "w")
    stream?.use { it.write(bytes) }
    stream != null
  }.getOrDefault(false)

  fun readText(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
  }.getOrNull()

  fun readBytes(context: Context, uri: Uri): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
  }.getOrNull()

  fun persistFolderPermission(context: Context, uri: Uri): Boolean = runCatching {
    context.contentResolver.takePersistableUriPermission(
      uri,
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
    true
  }.getOrDefault(false)

  private val AUTO_NAME_REGEX = Regex("""^lemonary-backup(?: \((\d+)\))?\.lmb$""", RegexOption.IGNORE_CASE)

  /** Picks the next unused lemonary-backup.lmb / lemonary-backup (N).lmb in the tree folder. */
  fun nextAutoBackupFileName(context: Context, treeUri: Uri): String {
    val used = mutableSetOf<Int>()
    runCatching {
      val resolver = context.contentResolver
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
      resolver.query(
        children,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { c ->
        while (c.moveToNext()) {
          val name = c.getString(0) ?: continue
          val match = AUTO_NAME_REGEX.matchEntire(name) ?: continue
          used.add(match.groupValues[1].toIntOrNull() ?: 1)
        }
      }
    }
    var n = 1
    while (n in used) n++
    return if (n == 1) AUTO_FILE_NAME else "lemonary-backup ($n).lmb"
  }

  /**
   * Writes encrypted [bytes] as [fileName] in the chosen tree folder without
   * touching older backup files. Returns null on success, or a short error.
   */
  fun writeToTree(context: Context, treeUri: Uri, bytes: ByteArray, fileName: String = AUTO_FILE_NAME): String? {
    return try {
      val resolver = context.contentResolver
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val parentDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      var fileUri: Uri? = null
      val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
      resolver.query(
        children,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { c ->
        while (c.moveToNext()) {
          if (c.getString(1) == fileName) {
            fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0))
            break
          }
        }
      }
      if (fileUri == null) {
        fileUri = runCatching {
          DocumentsContract.createDocument(resolver, parentDoc, "application/octet-stream", fileName)
        }.getOrNull() ?: DocumentsContract.createDocument(resolver, parentDoc, "text/plain", fileName)
      }
      val target = fileUri ?: return "Couldn't create the backup file in this folder."
      val stream = resolver.openOutputStream(target, "wt") ?: resolver.openOutputStream(target, "w")
        ?: return "Couldn't open the backup file for writing."
      stream.use { it.write(bytes) }
      null
    } catch (e: Exception) {
      e.message ?: "Folder access was lost."
    }
  }

  /**
   * Performs an auto-backup if enabled. Updates last-backup time or error in
   * settings. Returns true when a backup was written.
   */
  fun autoBackup(context: Context, repo: AppRepository, settingsStore: SettingsStore, versionName: String): Boolean {
    val s = settingsStore.settings.value
    if (!s.autoBackupEnabled) return false
    val tree = s.autoBackupTreeUri?.takeIf { it.isNotBlank() }
    if (tree == null) {
      settingsStore.update { it.copy(lastAutoBackupError = "Choose a backup folder first.") }
      return false
    }
    val treeUri = Uri.parse(tree)
    val fileName = s.autoBackupFileName ?: nextAutoBackupFileName(context, treeUri).also { name ->
      settingsStore.update { it.copy(autoBackupFileName = name) }
    }
    val text = encode(
      build(
        repo,
        settingsStore,
        versionName,
        sessions = if (s.includeBrowserData) collectSessions(repo) else emptyList(),
        blocklistFiles = collectBlocklistFiles(context),
        savedLogins = if (s.includeBrowserData) repo.exportSavedLogins() else emptyList(),
      ),
    )
    val bytes = BackupKeyStore.encryptAutoBackup(context, text)
    if (bytes == null) {
      settingsStore.update { it.copy(lastAutoBackupError = "Set a backup password to enable auto-backup.") }
      return false
    }
    val error = writeToTree(context, treeUri, bytes, fileName)
    settingsStore.update {
      if (error == null) it.copy(lastAutoBackupAt = System.currentTimeMillis(), lastAutoBackupError = null)
      else it.copy(lastAutoBackupError = error.take(160))
    }
    return error == null
  }
}
