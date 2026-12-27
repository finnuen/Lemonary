package com.finnuen.lemonary.sync

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.finnuen.lemonary.BuildConfig
import com.finnuen.lemonary.MainActivity
import com.finnuen.lemonary.data.AppRepository
import com.finnuen.lemonary.data.AppSettings
import com.finnuen.lemonary.data.BackupManager
import com.finnuen.lemonary.data.DataRefresh
import com.finnuen.lemonary.data.LemonaryDatabase
import com.finnuen.lemonary.data.SettingsStore
import com.finnuen.lemonary.util.AdBlocker
import com.finnuen.lemonary.util.SyncInterval
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object BackgroundSyncScheduler {
  const val WORK_NAME = "lemonary_background_sync"
  const val CATCHUP_WORK_NAME = "lemonary_background_catchup"

  fun constraints(): Constraints = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .setRequiresBatteryNotLow(true)
    .build()

  fun schedule(context: Context, enabled: Boolean, minutes: Int) {
    val wm = WorkManager.getInstance(context.applicationContext)
    if (!enabled) {
      wm.cancelUniqueWork(WORK_NAME)
      wm.cancelUniqueWork(CATCHUP_WORK_NAME)
      return
    }
    val interval = minutes.coerceAtLeast(SyncInterval.MIN_MINUTES).toLong()
    val request = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(interval, TimeUnit.MINUTES)
      .setConstraints(constraints())
      .build()
    wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
  }

  /** One-time continuation for sources left over after the run budget. */
  fun enqueueCatchup(context: Context) {
    val wm = WorkManager.getInstance(context.applicationContext)
    val request = OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
      .setConstraints(constraints())
      .setInputData(workDataOf(BackgroundSyncWorker.KEY_CATCHUP to true))
      .build()
    wm.enqueueUniqueWork(CATCHUP_WORK_NAME, ExistingWorkPolicy.KEEP, request)
  }
}

/**
 * Runs the same feed extractor in headless WebViews while the app is closed or
 * in the background. WorkManager scheduling is approximate; Doze can delay it.
 */
class BackgroundSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  private fun foregroundInfo(ctx: Context): ForegroundInfo {
    val manager = ctx.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Background sync",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Checks your sites in the background"
        setShowBadge(false)
      }
      manager?.createNotificationChannel(channel)
    }
    val intent = Intent(ctx, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pending = PendingIntent.getActivity(
      ctx,
      0,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_notify_sync)
      .setContentTitle("Lemonary")
      .setContentText("Syncing your sites…")
      .setOngoing(true)
      .setSilent(true)
      .setContentIntent(pending)
      .build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(NOTIFICATION_ID, notification)
    }
  }

  override suspend fun doWork(): Result {
    val ctx = applicationContext
    val settingsStore = SettingsStore(ctx)
    val settings = settingsStore.settings.value
    if (!settings.backgroundSyncEnabled) {
      return Result.success()
    }
    if (!android.provider.Settings.canDrawOverlays(ctx)) {
      // Without a small visible overlay window Chromium suspends client-side
      // page rendering while the app is in the background.
      settingsStore.update {
        it.copy(lastBackgroundSyncError = "Allow Display over other apps to sync in the background")
      }
      postPermissionAlert(ctx)
      return Result.success()
    }
    val isCatchup = inputData.getBoolean(KEY_CATCHUP, false)
    val now = System.currentTimeMillis()
    // Skip WebView/FGS entirely when every complete site was synced recently.
    val db = LemonaryDatabase(ctx)
    val repo = AppRepository(db)
    val snap = try {
      withContext(Dispatchers.IO) { repo.snapshot() }
    } finally {
      db.close()
    }
    val due = dueTargets(snap.sources, settings, now)
    if (due.isEmpty()) {
      return try {
        withContext(Dispatchers.IO) {
          val backupDb = LemonaryDatabase(ctx)
          try {
            BackupManager.autoBackup(ctx, AppRepository(backupDb), settingsStore, BuildConfig.VERSION_NAME)
          } finally {
            backupDb.close()
          }
        }
        settingsStore.update { it.copy(lastBackgroundSyncAt = now, lastBackgroundSyncError = null) }
        Result.success()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        Log.w(TAG, "background backup failed: $message")
        settingsStore.update { it.copy(lastBackgroundSyncError = message.take(180)) }
        Result.success()
      }
    }
    // A short data-sync foreground service keeps the process foreground for
    // the few minutes the sync runs; only started when there is due work.
    runCatching { setForeground(foregroundInfo(ctx)) }
    return try {
      var allOk = true
      withContext(Dispatchers.Main.immediate) {
        allOk = runOnce(ctx, settingsStore, settings, due, isCatchup)
      }
      settingsStore.update { it.copy(lastBackgroundSyncAt = System.currentTimeMillis(), lastBackgroundSyncError = null) }
      if (!allOk && runAttemptCount < 2) Result.retry() else Result.success()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
      Log.w(TAG, "background sync failed: $message")
      settingsStore.update { it.copy(lastBackgroundSyncError = message.take(180)) }
      if (runAttemptCount < 2) Result.retry() else Result.success()
    }
  }

  private fun dueTargets(
    sources: List<com.finnuen.lemonary.data.Source>,
    settings: AppSettings,
    now: Long,
  ): List<com.finnuen.lemonary.data.Source> {
    val intervalMs = settings.backgroundSyncMinutes.coerceAtLeast(60) * 60_000L
    val dueAge = (intervalMs / 2).coerceAtLeast(30 * 60_000L)
    return sources
      .filter { it.isSetupComplete && it.hasAnyFeed && !it.needsLogin }
      .filter { it.lastSyncAt == null || now - it.lastSyncAt >= dueAge }
      .sortedBy { it.lastSyncAt ?: 0L }
  }

  private suspend fun runOnce(
    ctx: Context,
    settingsStore: SettingsStore,
    settings: AppSettings,
    targets: List<com.finnuen.lemonary.data.Source>,
    isCatchup: Boolean,
  ): Boolean {
    val db = LemonaryDatabase(ctx)
    val repo = AppRepository(db)
    val pool = PagePool(WORKERS)
    val webViews = mutableListOf<WebView>()
    val overlays = mutableListOf<Pair<WindowManager, View>>()
    var allOk = true
    try {
      val beforeUpdateId = withContext(Dispatchers.IO) { repo.maxUpdateId() }
      val extractor = ctx.assets.open("feed_extractor.js").bufferedReader().use { it.readText() }
      val hook = ctx.assets.open("capture_hook.js").bufferedReader().use { it.readText() }
      for (index in 0 until WORKERS) {
        val web = createHeadlessWebView(ctx, hook, pool, index)
        webViews += web
        attachOverlay(ctx, web, overlays)
        pool.attach(index, PageReader(web, extractor, emptySettleMs = BACKGROUND_EMPTY_SETTLE_MS))
      }
      val syncer = FeedSyncer(repo, pool, retryEnabled = { settings.autoRetryEnabled })
      val deadline = System.currentTimeMillis() + RUN_BUDGET_MS
      for (source in targets) {
        currentCoroutineContext().ensureActive()
        if (System.currentTimeMillis() >= deadline) {
          allOk = false
          if (!isCatchup) BackgroundSyncScheduler.enqueueCatchup(ctx)
          break
        }
        val outcome = runCatching { syncer.syncSource(source, System.currentTimeMillis()) }
          .onFailure { Log.i(TAG, "sync failed for ${source.name}: ${it.message}") }
          .getOrNull()
        if (outcome == null || outcome.hadWarning) allOk = false
      }
      val newTitles = withContext(Dispatchers.IO) { repo.unreadUpdatesAfter(beforeUpdateId) }
      if (newTitles.isNotEmpty() && settings.backgroundSyncEnabled) {
        postUpdatesAlert(ctx, newTitles)
      }
      withContext(Dispatchers.IO) {
        BackupManager.autoBackup(ctx, repo, settingsStore, BuildConfig.VERSION_NAME)
      }
    } finally {
      for ((wm, container) in overlays) {
        runCatching { wm.removeView(container) }
      }
      for (web in webViews) {
        runCatching { web.stopLoading() }
        runCatching { web.destroy() }
      }
      runCatching { CookieManager.getInstance().flush() }
      pool.close()
      db.close()
      DataRefresh.notifyChanged()
    }
    return allOk
  }

  private fun canNotify(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
  }

  private fun ensureAlertChannel(ctx: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = ctx.getSystemService(NotificationManager::class.java)
      if (manager?.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
        val channel = NotificationChannel(
          ALERT_CHANNEL_ID,
          "Lemonary alerts",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "New chapters/episodes and background sync alerts"
        }
        manager?.createNotificationChannel(channel)
      }
    }
  }

  private fun postUpdatesAlert(ctx: Context, titles: List<String>) {
    if (!canNotify(ctx)) return
    ensureAlertChannel(ctx)
    val count = titles.size
    val title = if (count == 1) "New update" else "$count new updates"
    val text = if (count == 1) titles.first() else titles.joinToString(" · ")
    val intent = Intent(ctx, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra("open_updates", true)
    }
    val pending = PendingIntent.getActivity(
      ctx,
      NOTIFICATION_ID + 1,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(ctx, ALERT_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_notify_sync)
      .setContentTitle(title)
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(text))
      .setAutoCancel(true)
      .setContentIntent(pending)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .build()
    runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID + 1, notification) }
  }

  private fun postPermissionAlert(ctx: Context) {
    if (!canNotify(ctx)) return
    ensureAlertChannel(ctx)
    val intent = Intent(
      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
      Uri.parse("package:${ctx.packageName}"),
    ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
    val pending = PendingIntent.getActivity(
      ctx,
      NOTIFICATION_ID + 2,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(ctx, ALERT_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_notify_sync)
      .setContentTitle("Background sync needs permission")
      .setContentText("Allow Display over other apps so Lemonary can sync in the background.")
      .setAutoCancel(true)
      .setContentIntent(pending)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .build()
    runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID + 2, notification) }
  }

  private fun attachOverlay(ctx: Context, web: WebView, overlays: MutableList<Pair<WindowManager, View>>) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
      val wm = ctx.getSystemService(WindowManager::class.java)
      val widthPx = (ctx.resources.displayMetrics.density * 360f).toInt().coerceAtLeast(360)
      val heightPx = (ctx.resources.displayMetrics.density * 640f).toInt().coerceAtLeast(640)
      val container = FrameLayout(ctx)
      container.setBackgroundColor(Color.TRANSPARENT)
      (web.parent as? ViewGroup)?.removeView(web)
      container.addView(
        web,
        FrameLayout.LayoutParams(widthPx, heightPx),
      )
      val params = WindowManager.LayoutParams(
        widthPx,
        heightPx,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 0
        y = 0
        // Practically invisible, but a real-sized visible window so Chromium
        // produces frames and client-rendered lists mount while in background.
        alpha = 0.01f
      }
      wm.addView(container, params)
      overlays += wm to container
    }
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun createHeadlessWebView(ctx: Context, hook: String, pool: PagePool, index: Int): WebView {
    val pageUrlRef = java.util.concurrent.atomic.AtomicReference<String?>(null)
    val web = WebView(ctx)
    web.layoutParams = ViewGroup.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT,
    )
    // A detached WebView still needs a real measured size so CSS viewport
    // units resolve like the visible hidden pool (360dp x 640dp at 3x).
    val widthPx = (ctx.resources.displayMetrics.density * 360f).toInt().coerceAtLeast(360)
    val heightPx = (ctx.resources.displayMetrics.density * 640f).toInt().coerceAtLeast(640)
    web.measure(
      View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
    )
    web.layout(0, 0, widthPx, heightPx)
    web.setBackgroundColor(Color.TRANSPARENT)
    web.visibility = View.VISIBLE
    // A detached WebView is otherwise treated as hidden by Chromium, which
    // pauses requestAnimationFrame/IntersectionObserver and leaves SPA lists
    // unrendered. Make it believe its window is visible and timers are active.
    runCatching {
      web.onResume()
      web.resumeTimers()
      web.dispatchWindowVisibilityChanged(View.VISIBLE)
      web.onVisibilityAggregated(true)
    }
    web.isFocusable = false
    web.isFocusableInTouchMode = false
    web.settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      databaseEnabled = true
      useWideViewPort = true
      loadWithOverviewMode = true
      builtInZoomControls = false
      displayZoomControls = false
      setSupportMultipleWindows(false)
      javaScriptCanOpenWindowsAutomatically = false
      mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
      cacheMode = WebSettings.LOAD_DEFAULT
      // Keep images enabled here: in a backgrounded process Chromium defers
      // subresource loading when image loading is disabled as well.
      blockNetworkImage = false
      loadsImagesAutomatically = true
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
    try {
      if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        WebViewCompat.addDocumentStartJavaScript(web, hook, setOf("*"))
      }
    } catch (_: Exception) {
      // Extractor still works from the rendered page without capture hooks.
    }
    web.webViewClient = object : WebViewClient() {
      override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        AdBlocker.intercept(ctx, request, pageUrlRef.get())?.let { return it }
        return super.shouldInterceptRequest(view, request)
      }

      override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return false
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return true
        val target = uri.host.orEmpty()
        val reader = pool.readerAt(index)
        if (reader != null && !reader.isHostAllowed(target)) {
          reader.onPageError("Page tried to leave the site")
          return true
        }
        return false
      }

      override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (!url.isNullOrBlank()) pageUrlRef.set(url)
        pool.readerAt(index)?.onPageStarted(url)
      }

      override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: android.webkit.WebResourceError?,
      ) {
        super.onReceivedError(view, request, error)
        if (request?.isForMainFrame == true) {
          pool.readerAt(index)?.onPageError(error?.description?.toString())
        }
      }
    }
    return web
  }

  companion object {
    private const val TAG = "LemonaryBgSync"
    private const val CHANNEL_ID = "background_sync"
    private const val ALERT_CHANNEL_ID = "lemonary_alerts"
    private const val NOTIFICATION_ID = 4101
    const val KEY_CATCHUP = "catchup"
    // One sequential headless WebView is lighter than three parallel ones.
    private const val WORKERS = 1
    private const val RUN_BUDGET_MS = 7 * 60 * 1000L
    // Headless pages are a little slower to finish client-side lists.
    private const val BACKGROUND_EMPTY_SETTLE_MS = 12_000L
  }
}
