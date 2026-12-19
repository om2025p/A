package dev.openhands.cloud

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import dev.openhands.cloud.data.NetworkStatus
import dev.openhands.cloud.data.PageStatus
import dev.openhands.cloud.data.SandboxStatus
import dev.openhands.cloud.data.ServiceStatus
import dev.openhands.cloud.data.SessionError
import dev.openhands.cloud.data.SessionSnapshot
import dev.openhands.cloud.service.SessionService
import dev.openhands.cloud.ui.AppIntents
import dev.openhands.cloud.ui.SettingsActivity
import dev.openhands.cloud.ui.TemporaryWebActivity
import dev.openhands.cloud.ui.StatusFormatter
import dev.openhands.cloud.web.DownloadHandler
import dev.openhands.cloud.web.DownloadRequest
import dev.openhands.cloud.web.ExternalLinkHandler
import dev.openhands.cloud.web.OpenHandsUrls
import dev.openhands.cloud.web.WebSession
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), WebSession.Listener {
    private lateinit var root: View
    private lateinit var toolbar: MaterialToolbar
    private lateinit var webViewHost: android.widget.FrameLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var errorOverlay: View
    private lateinit var errorTitle: TextView
    private lateinit var errorBody: TextView
    private lateinit var errorRetryButton: MaterialButton
    private lateinit var errorConversationsButton: MaterialButton
    private lateinit var errorNetworkSettingsButton: MaterialButton

    private lateinit var offlineBanner: View
    private lateinit var offlineRetryButton: MaterialButton
    private lateinit var limitedBanner: View
    private lateinit var limitedSettingsButton: MaterialButton
    private lateinit var sandboxBanner: View
    private lateinit var sandboxEvidence: TextView
    private lateinit var sandboxListButton: MaterialButton
    private lateinit var sandboxNewButton: MaterialButton
    private lateinit var sandboxRecheckButton: MaterialButton
    private lateinit var sandboxDismissButton: MaterialButton
    private lateinit var rendererBanner: View
    private lateinit var rendererTitle: TextView
    private lateinit var rendererBody: TextView
    private lateinit var rendererRecoverButton: MaterialButton
    private lateinit var restoreBanner: View
    private lateinit var restoreBody: TextView
    private lateinit var restoreListButton: MaterialButton
    private lateinit var restoreDismissButton: MaterialButton
    private lateinit var notificationPermissionBanner: View
    private lateinit var notificationPermissionButton: MaterialButton
    private lateinit var notificationPermissionDismiss: MaterialButton

    private var session: WebSession? = null
    private var resumed = false
    private var pendingIntent: Intent? = null
    private var lastNetwork: NetworkStatus = NetworkStatus.Unknown
    private var lastPage: PageStatus = PageStatus.Idle
    private var lastSandbox: SandboxStatus = SandboxStatus.Unknown
    private var lastService: ServiceStatus = ServiceStatus.Stopped
    private var notificationBannerDismissed = false
    private var notificationPermissionRequested = false
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingDownload: DownloadRequest? = null
    private var fullscreen = false

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        callback?.onReceiveValue(if (uris.isNullOrEmpty()) null else uris.toTypedArray())
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val request = pendingDownload
        pendingDownload = null
        if (granted && request != null) {
            enqueueDownload(request)
        } else {
            snack(getString(R.string.main_download_permission))
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        updateNotificationBanner()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        bindViews()
        applyInsets()
        setupToolbar()
        setupBanners()
        setupBackHandling()
        setFullscreen(savedInstanceState?.getBoolean(KEY_FULLSCREEN) == true, announce = false)
        observeState()
        observeSettings()
        setupSession(savedInstanceState)
        handleIntent(intent)
        updateNotificationBanner()
    }

    private fun bindViews() {
        root = findViewById(R.id.root)
        toolbar = findViewById(R.id.toolbar)
        webViewHost = findViewById(R.id.webViewHost)
        progressBar = findViewById(R.id.progressBar)
        errorOverlay = findViewById(R.id.errorOverlay)
        errorTitle = findViewById(R.id.errorTitle)
        errorBody = findViewById(R.id.errorBody)
        errorRetryButton = findViewById(R.id.errorRetryButton)
        errorConversationsButton = findViewById(R.id.errorConversationsButton)
        errorNetworkSettingsButton = findViewById(R.id.errorNetworkSettingsButton)

        offlineBanner = findViewById(R.id.offlineBanner)
        offlineRetryButton = findViewById(R.id.offlineRetryButton)
        limitedBanner = findViewById(R.id.limitedBanner)
        limitedSettingsButton = findViewById(R.id.limitedSettingsButton)
        sandboxBanner = findViewById(R.id.sandboxBanner)
        sandboxEvidence = findViewById(R.id.sandboxEvidence)
        sandboxListButton = findViewById(R.id.sandboxListButton)
        sandboxNewButton = findViewById(R.id.sandboxNewButton)
        sandboxRecheckButton = findViewById(R.id.sandboxRecheckButton)
        sandboxDismissButton = findViewById(R.id.sandboxDismissButton)
        rendererBanner = findViewById(R.id.rendererBanner)
        rendererTitle = findViewById(R.id.rendererTitle)
        rendererBody = findViewById(R.id.rendererBody)
        rendererRecoverButton = findViewById(R.id.rendererRecoverButton)
        restoreBanner = findViewById(R.id.restoreBanner)
        restoreBody = findViewById(R.id.restoreBody)
        restoreListButton = findViewById(R.id.restoreListButton)
        restoreDismissButton = findViewById(R.id.restoreDismissButton)
        notificationPermissionBanner = findViewById(R.id.notificationPermissionBanner)
        notificationPermissionButton = findViewById(R.id.notificationPermissionButton)
        notificationPermissionDismiss = findViewById(R.id.notificationPermissionDismiss)
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val left = if (fullscreen) 0 else bars.left
            val top = if (fullscreen) 0 else bars.top
            val right = if (fullscreen) 0 else bars.right
            val bottom = if (fullscreen) ime.bottom else maxOf(bars.bottom, ime.bottom)
            view.setPadding(left, top, right, bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun setupToolbar() {
        toolbar.setNavigationOnClickListener { handleBack() }
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_reload -> confirmReload()
                R.id.action_recover -> performRecover()
                R.id.action_select_text -> enableTextSelection()
                R.id.action_fullscreen -> setFullscreen(!fullscreen)
                R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
                R.id.action_status -> showStatusDialog()
                R.id.action_conversations -> session?.goToConversations()
                R.id.action_save_snapshot -> saveSnapshotManually()
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
    }

    private fun enableTextSelection() {
        session?.enableTextSelection()
        snack(getString(R.string.text_selection_enabled))
    }

    private fun setupBanners() {
        offlineBanner.isVisible = false
        limitedBanner.isVisible = false
        sandboxBanner.isVisible = false
        rendererBanner.isVisible = false
        restoreBanner.isVisible = false
        notificationPermissionBanner.isVisible = false
        errorOverlay.isVisible = false

        offlineRetryButton.setOnClickListener { performRecover() }
        limitedSettingsButton.setOnClickListener { openWirelessSettings() }
        sandboxListButton.setOnClickListener {
            session?.goToConversations()
            sandboxBanner.isVisible = false
        }
        sandboxNewButton.setOnClickListener {
            session?.goToConversations()
            sandboxBanner.isVisible = false
        }
        sandboxRecheckButton.setOnClickListener { session?.recheckSandbox() }
        sandboxDismissButton.setOnClickListener { session?.dismissSandboxBanner() }
        rendererRecoverButton.setOnClickListener { performRecover() }
        restoreListButton.setOnClickListener {
            session?.goToConversations()
            restoreBanner.isVisible = false
        }
        restoreDismissButton.setOnClickListener { restoreBanner.isVisible = false }
        notificationPermissionButton.setOnClickListener { requestNotificationPermission() }
        notificationPermissionDismiss.setOnClickListener {
            notificationBannerDismissed = true
            notificationPermissionBanner.isVisible = false
        }
        errorRetryButton.setOnClickListener { performRecover() }
        errorConversationsButton.setOnClickListener { session?.goToConversations() }
        errorNetworkSettingsButton.setOnClickListener { openWirelessSettings() }
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = handleBack()
            },
        )
    }

    private fun handleBack() {
        if (fullscreen) {
            setFullscreen(false)
            return
        }
        if (errorOverlay.isVisible) {
            session?.goToConversations()
            return
        }
        if (session?.goBack() == true) return
        if (lastSandbox is SandboxStatus.Lost) {
            session?.goToConversations()
            return
        }
        // Backgrounding preserves the Activity, process and WebView.
        moveTaskToBack(true)
    }

    private fun setupSession(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            runCatching { AppGraph.settings.awaitCurrent() }
            val snapshot = runCatching { AppGraph.sessions.load() }.getOrNull()
            if (isFinishing || isDestroyed) return@launch
            val created = runCatching {
                WebSession(this@MainActivity, webViewHost, this@MainActivity)
            }.getOrElse { error ->
                webViewHost.removeAllViews()
                val failure = PageStatus.Failed(
                    null,
                    SessionError.Unknown(-1, error.message ?: "WebView init failed"),
                )
                AppGraph.appState.page.value = failure
                renderPage(failure)
                return@launch
            }
            session = created
            created.start(savedInstanceState, snapshot)
            if (resumed) created.onResume()
            pendingIntent?.let {
                val deferred = it
                pendingIntent = null
                handleIntent(deferred)
            }
            renderPage(lastPage)
            renderSandbox(lastSandbox)
            updateNotificationBanner()
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    AppGraph.appState.connectivity.collect { status ->
                        lastNetwork = status
                        renderConnectivity(status)
                        session?.onConnectivityChanged(status)
                    }
                }
                launch {
                    AppGraph.appState.page.collect { status ->
                        lastPage = status
                        renderPage(status)
                    }
                }
                launch {
                    AppGraph.appState.sandbox.collect { status ->
                        lastSandbox = status
                        renderSandbox(status)
                    }
                }
                launch {
                    AppGraph.appState.service.collect { status ->
                        lastService = status
                    }
                }
            }
        }
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            runCatching { AppGraph.settings.awaitCurrent() }
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AppGraph.settings.current.collect { settings ->
                    applySecureFlag(settings.blockScreenshots)
                    SessionService.sync(this@MainActivity, settings.persistentNotification)
                    if (settings.persistentNotification &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !hasNotificationPermission() &&
                        !settings.notificationPermissionAsked &&
                        !notificationPermissionRequested
                    ) {
                        notificationPermissionRequested = true
                        AppGraph.scope().launch {
                            AppGraph.settings.setNotificationPermissionAsked(true)
                        }
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    updateNotificationBanner()
                }
            }
        }
    }

    private fun renderConnectivity(status: NetworkStatus) {
        offlineBanner.isVisible = status is NetworkStatus.Offline
        limitedBanner.isVisible = status is NetworkStatus.Limited
        updateToolbarSubtitle()
    }

    private fun renderPage(status: PageStatus) {
        when (status) {
            is PageStatus.Loading -> {
                progressBar.isVisible = true
                progressBar.isIndeterminate = status.progress <= 0
                if (!progressBar.isIndeterminate) progressBar.progress = status.progress
                errorOverlay.isVisible = false
                rendererBanner.isVisible = false
            }
            is PageStatus.Ready -> {
                progressBar.isVisible = false
                errorOverlay.isVisible = false
                rendererBanner.isVisible = false
            }
            is PageStatus.Failed -> {
                progressBar.isVisible = false
                if (lastSandbox is SandboxStatus.Lost) {
                    errorOverlay.isVisible = false
                } else {
                    showError(status.error)
                }
                rendererBanner.isVisible = false
            }
            PageStatus.RendererLost -> {
                progressBar.isVisible = false
                errorOverlay.isVisible = false
                rendererTitle.setText(R.string.banner_renderer_title)
                rendererBody.setText(R.string.banner_renderer_body)
                rendererBanner.isVisible = true
            }
            PageStatus.RendererUnresponsive -> {
                progressBar.isVisible = false
                errorOverlay.isVisible = false
                rendererTitle.setText(R.string.banner_unresponsive_title)
                rendererBody.setText(R.string.banner_unresponsive_body)
                rendererBanner.isVisible = true
            }
            PageStatus.Idle -> {
                progressBar.isVisible = false
                errorOverlay.isVisible = false
                rendererBanner.isVisible = false
            }
        }
        updateToolbarSubtitle()
    }

    private fun renderSandbox(status: SandboxStatus) {
        when (status) {
            is SandboxStatus.Lost -> {
                sandboxBanner.isVisible = true
                sandboxEvidence.isVisible = status.evidence.isNotBlank()
                if (status.evidence.isNotBlank()) {
                    sandboxEvidence.text = getString(
                        R.string.banner_sandbox_evidence,
                        status.evidence.take(220),
                    )
                }
                errorOverlay.isVisible = false
            }
            else -> sandboxBanner.isVisible = false
        }
        updateToolbarSubtitle()
    }

    private fun showError(error: SessionError) {
        if (lastSandbox is SandboxStatus.Lost) {
            errorOverlay.isVisible = false
            return
        }
        errorTitle.text = StatusFormatter.errorTitle(this, error)
        errorBody.text = StatusFormatter.errorBody(this, error)
        errorRetryButton.isVisible = error.retryable
        errorNetworkSettingsButton.isVisible = error is SessionError.Offline ||
            error is SessionError.Dns ||
            error is SessionError.Timeout
        errorConversationsButton.isVisible = true
        errorOverlay.isVisible = true
    }

    private fun updateToolbarSubtitle() {
        toolbar.subtitle = StatusFormatter.toolbarSubtitle(this, lastNetwork, lastPage, lastSandbox)
    }

    private fun updateNotificationBanner() {
        if (!::notificationPermissionBanner.isInitialized) return
        val settings = AppGraph.settings.current.value
        val allowed = NotificationManagerCompat.from(this).areNotificationsEnabled()
        if (allowed) notificationBannerDismissed = false
        notificationPermissionBanner.isVisible =
            settings.persistentNotification && !allowed && !notificationBannerDismissed
    }

    private fun applySecureFlag(blockScreenshots: Boolean) {
        if (blockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (hasNotificationPermission()) {
                updateNotificationBanner()
                return
            }
            if (notificationPermissionRequested &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                openNotificationSettings()
                return
            }
            notificationPermissionRequested = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        runCatching { startActivity(intent) }
    }

    private fun openWirelessSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
    }

    private fun confirmReload() {
        val current = session ?: return
        if (lastSandbox is SandboxStatus.Lost) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.main_sandbox_reload_warning_title)
                .setMessage(R.string.main_sandbox_reload_warning_body)
                .setPositiveButton(R.string.main_sandbox_reload_anyway) { _, _ -> current.reloadManually() }
                .setNeutralButton(R.string.main_sandbox_go_list) { _, _ -> current.goToConversations() }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
            return
        }
        if (current.shouldConfirmManualReload()) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.main_manual_loop_title)
                .setMessage(R.string.main_manual_loop_body)
                .setPositiveButton(R.string.action_manual_reload) { _, _ -> current.reloadManually() }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
            return
        }
        current.reloadManually()
    }

    private fun performRecover() {
        val current = session ?: return
        showRecoveryResult(current.recoverSession())
    }

    private fun showRecoveryResult(result: WebSession.RecoveryResult) {
        val message = when (result) {
            WebSession.RecoveryResult.Healthy -> getString(R.string.main_recover_result_healthy)
            WebSession.RecoveryResult.Reloaded -> getString(R.string.main_recover_result_reloaded)
            WebSession.RecoveryResult.RendererRecreated -> getString(R.string.main_recover_result_renderer)
            WebSession.RecoveryResult.SandboxLost -> getString(R.string.main_recover_result_sandbox)
            WebSession.RecoveryResult.Offline -> getString(R.string.main_recover_result_offline)
            WebSession.RecoveryResult.Throttled -> getString(R.string.main_recover_result_throttled)
            is WebSession.RecoveryResult.Failed -> getString(R.string.main_recover_result_failed)
        }
        snack(message)
    }

    private fun saveSnapshotManually() {
        val current = session ?: return
        current.captureAndSaveSnapshot { saved ->
            snack(
                if (saved) getString(R.string.settings_saved) else getString(R.string.settings_saved_failed),
            )
        }
    }

    private fun showStatusDialog() {
        val url = AppGraph.appState.currentUrl.value ?: "—"
        val saved = StatusFormatter.savedAt(this, AppGraph.appState.lastSavedAt.value)
        val text = buildString {
            append(getString(R.string.settings_status_network)).append(": ")
            append(StatusFormatter.network(this@MainActivity, lastNetwork)).append('\n')
            append(getString(R.string.settings_status_page)).append(": ")
            append(StatusFormatter.page(this@MainActivity, lastPage)).append('\n')
            append(getString(R.string.settings_status_service)).append(": ")
            append(StatusFormatter.service(this@MainActivity, lastService)).append('\n')
            append(getString(R.string.settings_status_sandbox)).append(": ")
            append(StatusFormatter.sandbox(this@MainActivity, lastSandbox)).append('\n')
            append(getString(R.string.settings_status_last_saved)).append(": ")
            append(saved).append('\n')
            append(getString(R.string.settings_status_current_url)).append(": ")
            append(url)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.main_status_dialog_title)
            .setMessage(text)
            .setPositiveButton(R.string.main_status_dialog_close, null)
            .show()
    }

    private fun setFullscreen(enabled: Boolean, announce: Boolean = true) {
        if (fullscreen == enabled) {
            if (enabled) hideSystemBars()
            return
        }
        fullscreen = enabled
        toolbar.isVisible = !enabled
        if (enabled) {
            hideSystemBars()
        } else {
            showSystemBars()
        }
        ViewCompat.requestApplyInsets(root)
        invalidateOptionsMenu()
        if (announce) {
            snack(getString(if (enabled) R.string.fullscreen_entered else R.string.fullscreen_exited))
        }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, root)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun showSystemBars() {
        WindowCompat.getInsetsController(window, root)
            .show(WindowInsetsCompat.Type.systemBars())
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (session == null) {
            pendingIntent = Intent(intent)
            return
        }
        val action = intent.action ?: return
        if (action != AppIntents.ACTION_OPEN &&
            action != Intent.ACTION_VIEW &&
            !AppIntents.isInternal(this, intent)
        ) {
            return
        }
        when (action) {
            AppIntents.ACTION_RELOAD -> confirmReload()
            AppIntents.ACTION_RECOVER -> performRecover()
            AppIntents.ACTION_CONVERSATIONS -> session?.goToConversations()
            AppIntents.ACTION_SAVE_SNAPSHOT -> saveSnapshotManually()
            AppIntents.ACTION_RESET_SESSION -> session?.resetSession()
            AppIntents.ACTION_OPEN -> {
                intent.getStringExtra(AppIntents.EXTRA_URL)?.let { navigateSafely(it) }
            }
            Intent.ACTION_VIEW -> intent.data?.let { openDeepLink(it) }
        }
    }

    private fun openDeepLink(uri: Uri) {
        if (uri.scheme.equals("openhandscloud", ignoreCase = true)) {
            uri.getQueryParameter("url")?.let { navigateSafely(it) }
            return
        }
        if (uri.scheme.equals("https", ignoreCase = true) && OpenHandsUrls.isOpenHandsHost(uri.host)) {
            navigateSafely(uri.toString())
            return
        }
        openExternalLink(uri)
    }

    private fun openExternalLink(uri: Uri) {
        val useCustomTabs = AppGraph.settings.current.value.useChromeCustomTabs
        val forcePreviewTab = OpenHandsUrls.isRuntimePreviewHost(uri.host)
        if ((useCustomTabs || forcePreviewTab) && ExternalLinkHandler.openInCustomTab(this, uri)) return
        if (!useCustomTabs && !forcePreviewTab && ExternalLinkHandler.open(this, uri, false)) return
        if (TemporaryWebActivity.start(this, uri)) return
        if (ExternalLinkHandler.open(this, uri, false)) return
        snack(getString(R.string.main_open_external_failed))
    }

    private fun navigateSafely(rawUrl: String) {
        if (session?.navigateTo(rawUrl) == false) {
            snack(getString(R.string.main_http_blocked))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        session?.onResume()
        updateNotificationBanner()
        if (fullscreen) hideSystemBars()
    }

    override fun onPause() {
        resumed = false
        session?.onPause()
        super.onPause()
    }

    override fun onStop() {
        session?.saveSnapshotNow()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_FULLSCREEN, fullscreen)
        session?.onSaveInstanceState(outState)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && fullscreen) hideSystemBars()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (fullscreen) hideSystemBars()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        session?.onTrimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        session?.saveSnapshotNow()
    }

    override fun onDestroy() {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        session?.destroy()
        session = null
        super.onDestroy()
    }

    override fun onFileChooserRequested(
        params: WebChromeClient.FileChooserParams,
        callback: ValueCallback<Array<Uri>>,
    ) {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = callback
        val mimeTypes = params.acceptTypes
            .filter { it.contains('/') }
            .ifEmpty { listOf("*/*") }
            .toTypedArray()
        runCatching { fileChooserLauncher.launch(mimeTypes) }
            .onFailure {
                pendingFileCallback = null
                callback.onReceiveValue(null)
                snack(getString(R.string.main_open_external_failed))
            }
    }

    override fun onDownloadRequested(request: DownloadRequest) {
        if (DownloadHandler.requiresLegacyStoragePermission() &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownload = request
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            enqueueDownload(request)
        }
    }

    private fun enqueueDownload(request: DownloadRequest) {
        if (DownloadHandler.enqueue(this, request)) {
            snack(getString(R.string.main_download_started))
        } else {
            snack(getString(R.string.main_download_failed))
        }
    }

    override fun onExternalUrl(uri: Uri) {
        openExternalLink(uri)
    }

    override fun onSandboxLost(status: SandboxStatus.Lost) {
        snack(getString(R.string.banner_sandbox_title))
    }

    override fun onRendererLost() {
        rendererTitle.setText(R.string.banner_renderer_title)
        rendererBody.setText(R.string.banner_renderer_body)
        rendererBanner.isVisible = true
    }

    override fun onRestoreBanner(snapshot: SessionSnapshot) {
        restoreBanner.isVisible = true
        restoreBody.text = if (lastNetwork is NetworkStatus.Offline) {
            getString(R.string.banner_restored_offline)
        } else {
            getString(
                R.string.banner_restored_body,
                StatusFormatter.savedAt(this, snapshot.savedAt),
            )
        }
    }

    override fun onMessage(message: String) {
        snack(message)
    }

    private fun snack(message: String) {
        Snackbar.make(root, message, Snackbar.LENGTH_LONG).show()
    }

    private companion object {
        const val KEY_FULLSCREEN = "openhands.fullscreen"
    }
}
