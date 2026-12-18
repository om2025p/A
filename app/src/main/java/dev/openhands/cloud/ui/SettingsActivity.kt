package dev.openhands.cloud.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar
import dev.openhands.cloud.AppGraph
import dev.openhands.cloud.BuildConfig
import dev.openhands.cloud.R
import dev.openhands.cloud.data.AppSettings
import dev.openhands.cloud.service.SessionService
import dev.openhands.cloud.util.BatteryOptimizationHelper
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine

class SettingsActivity : AppCompatActivity() {
    private lateinit var root: View
    private lateinit var toolbar: MaterialToolbar
    private lateinit var statusNetworkValue: TextView
    private lateinit var statusPageValue: TextView
    private lateinit var statusServiceValue: TextView
    private lateinit var statusSandboxValue: TextView
    private lateinit var statusSavedValue: TextView
    private lateinit var statusUrlValue: TextView
    private lateinit var recoverButton: MaterialButton
    private lateinit var saveSnapshotButton: MaterialButton
    private lateinit var conversationsButton: MaterialButton
    private lateinit var notificationSwitch: MaterialSwitch
    private lateinit var keepTaskSwitch: MaterialSwitch
    private lateinit var keepAwakeSwitch: MaterialSwitch
    private lateinit var notificationPermissionStatus: TextView
    private lateinit var notificationPermissionButton: MaterialButton
    private lateinit var batteryStatus: TextView
    private lateinit var batteryButton: MaterialButton
    private lateinit var autoRestoreSwitch: MaterialSwitch
    private lateinit var sandboxDetectionSwitch: MaterialSwitch
    private lateinit var intervalSlider: Slider
    private lateinit var intervalValue: TextView
    private lateinit var pauseTimersSwitch: MaterialSwitch
    private lateinit var autoRetrySwitch: MaterialSwitch
    private lateinit var externalLinksSwitch: MaterialSwitch
    private lateinit var customTabsSwitch: MaterialSwitch
    private lateinit var blockScreenshotsSwitch: MaterialSwitch
    private lateinit var clearSessionButton: MaterialButton
    private lateinit var versionValue: TextView

    private var bindingSettings = false
    private var notificationPermissionRequested = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        updateNotificationPermissionUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        bindViews()
        applyInsets()
        toolbar.setNavigationOnClickListener { finish() }
        versionValue.text = getString(R.string.settings_about_version, BuildConfig.VERSION_NAME)
        setupListeners()
        observeSettings()
        observeState()
        updateBatteryStatus()
        updateNotificationPermissionUi()
    }

    private fun bindViews() {
        root = findViewById(R.id.root)
        toolbar = findViewById(R.id.toolbar)
        statusNetworkValue = findViewById(R.id.statusNetworkValue)
        statusPageValue = findViewById(R.id.statusPageValue)
        statusServiceValue = findViewById(R.id.statusServiceValue)
        statusSandboxValue = findViewById(R.id.statusSandboxValue)
        statusSavedValue = findViewById(R.id.statusSavedValue)
        statusUrlValue = findViewById(R.id.statusUrlValue)
        recoverButton = findViewById(R.id.recoverButton)
        saveSnapshotButton = findViewById(R.id.saveSnapshotButton)
        conversationsButton = findViewById(R.id.conversationsButton)
        notificationSwitch = findViewById(R.id.notificationSwitch)
        keepTaskSwitch = findViewById(R.id.keepTaskSwitch)
        keepAwakeSwitch = findViewById(R.id.keepAwakeSwitch)
        notificationPermissionStatus = findViewById(R.id.notificationPermissionStatus)
        notificationPermissionButton = findViewById(R.id.notificationPermissionButton)
        batteryStatus = findViewById(R.id.batteryStatus)
        batteryButton = findViewById(R.id.batteryButton)
        autoRestoreSwitch = findViewById(R.id.autoRestoreSwitch)
        sandboxDetectionSwitch = findViewById(R.id.sandboxDetectionSwitch)
        intervalSlider = findViewById(R.id.intervalSlider)
        intervalValue = findViewById(R.id.intervalValue)
        pauseTimersSwitch = findViewById(R.id.pauseTimersSwitch)
        autoRetrySwitch = findViewById(R.id.autoRetrySwitch)
        externalLinksSwitch = findViewById(R.id.externalLinksSwitch)
        customTabsSwitch = findViewById(R.id.customTabsSwitch)
        blockScreenshotsSwitch = findViewById(R.id.blockScreenshotsSwitch)
        clearSessionButton = findViewById(R.id.clearSessionButton)
        versionValue = findViewById(R.id.versionValue)
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun setupListeners() {
        notificationSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                AppGraph.settings.setPersistentNotification(checked)
                SessionService.sync(this@SettingsActivity, checked)
                updateNotificationPermissionUi()
                snack(
                    getString(
                        if (checked) R.string.settings_service_enabled_toast
                        else R.string.settings_service_disabled_toast,
                    ),
                )
            }
        }
        keepTaskSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setKeepServiceAfterTaskRemoved(checked) }
        }
        keepAwakeSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setKeepAwakeWithScreenOff(checked) }
        }
        autoRestoreSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setAutoRestoreLastConversation(checked) }
        }
        sandboxDetectionSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setSandboxDetection(checked) }
        }
        pauseTimersSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setPauseTimersInBackground(checked) }
        }
        autoRetrySwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setAutoRetryNetworkErrors(checked) }
        }
        externalLinksSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setOpenExternalLinksExternally(checked) }
        }
        customTabsSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setUseChromeCustomTabs(checked) }
        }
        blockScreenshotsSwitch.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            lifecycleScope.launch { AppGraph.settings.setBlockScreenshots(checked) }
        }
        intervalSlider.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || bindingSettings) return@addOnChangeListener
            intervalValue.text = getString(R.string.settings_session_interval_value, value.toInt())
            lifecycleScope.launch { AppGraph.settings.setInspectionIntervalSeconds(value.toInt()) }
        }
        batteryButton.setOnClickListener {
            if (!BatteryOptimizationHelper.requestIgnore(this)) {
                BatteryOptimizationHelper.openSettings(this)
            }
        }
        recoverButton.setOnClickListener {
            startActivity(AppIntents.main(this, AppIntents.ACTION_RECOVER))
            snack(getString(R.string.settings_recover_started))
        }
        saveSnapshotButton.setOnClickListener {
            startActivity(AppIntents.main(this, AppIntents.ACTION_SAVE_SNAPSHOT))
            snack(getString(R.string.settings_save_requested))
        }
        conversationsButton.setOnClickListener {
            startActivity(AppIntents.main(this, AppIntents.ACTION_CONVERSATIONS))
        }
        notificationPermissionButton.setOnClickListener { requestNotificationPermission() }
        clearSessionButton.setOnClickListener { confirmClearSession() }
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            runCatching { AppGraph.settings.awaitCurrent() }
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AppGraph.settings.current.collect { settings ->
                    applySettings(settings)
                    applySecureFlag(settings.blockScreenshots)
                    SessionService.sync(this@SettingsActivity, settings.persistentNotification)
                    updateNotificationPermissionUi()
                }
            }
        }
    }

    private fun applySettings(settings: AppSettings) {
        bindingSettings = true
        notificationSwitch.isChecked = settings.persistentNotification
        keepTaskSwitch.isChecked = settings.keepServiceAfterTaskRemoved
        keepAwakeSwitch.isChecked = settings.keepAwakeWithScreenOff
        autoRestoreSwitch.isChecked = settings.autoRestoreLastConversation
        sandboxDetectionSwitch.isChecked = settings.sandboxDetection
        pauseTimersSwitch.isChecked = settings.pauseTimersInBackground
        autoRetrySwitch.isChecked = settings.autoRetryNetworkErrors
        externalLinksSwitch.isChecked = settings.openExternalLinksExternally
        customTabsSwitch.isChecked = settings.useChromeCustomTabs
        blockScreenshotsSwitch.isChecked = settings.blockScreenshots
        intervalSlider.value = settings.inspectionIntervalSeconds.toFloat()
        intervalValue.text = getString(
            R.string.settings_session_interval_value,
            settings.inspectionIntervalSeconds,
        )
        bindingSettings = false
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    AppGraph.appState.connectivity.collect {
                        statusNetworkValue.text = StatusFormatter.network(this@SettingsActivity, it)
                    }
                }
                launch {
                    AppGraph.appState.page.collect {
                        statusPageValue.text = StatusFormatter.page(this@SettingsActivity, it)
                    }
                }
                launch {
                    AppGraph.appState.service.collect {
                        statusServiceValue.text = StatusFormatter.service(this@SettingsActivity, it)
                    }
                }
                launch {
                    AppGraph.appState.sandbox.collect {
                        statusSandboxValue.text = StatusFormatter.sandbox(this@SettingsActivity, it)
                    }
                }
                launch {
                    AppGraph.appState.lastSavedAt.collect {
                        statusSavedValue.text = StatusFormatter.savedAt(this@SettingsActivity, it)
                    }
                }
                launch {
                    AppGraph.appState.currentUrl.collect {
                        statusUrlValue.text = it ?: "—"
                    }
                }
            }
        }
    }

    private fun updateBatteryStatus() {
        batteryStatus.text = getString(
            if (BatteryOptimizationHelper.isIgnoringBatteryOptimizations(this)) {
                R.string.settings_battery_ignored
            } else {
                R.string.settings_battery_not_ignored
            },
        )
    }

    private fun updateNotificationPermissionUi() {
        if (!::notificationSwitch.isInitialized) return
        val enabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val show = AppGraph.settings.current.value.persistentNotification && !enabled
        notificationPermissionStatus.visibility = if (show) View.VISIBLE else View.GONE
        notificationPermissionButton.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                updateNotificationPermissionUi()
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

    private fun confirmClearSession() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_clear_title)
            .setMessage(R.string.settings_clear_body)
            .setPositiveButton(R.string.settings_clear_confirm) { _, _ -> clearSession() }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun clearSession() {
        lifecycleScope.launch {
            withTimeoutOrNull(3_000L) { clearCookies() }
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            AppGraph.sessions.clear()
            AppGraph.appState.resetPage()
            startActivity(AppIntents.main(this@SettingsActivity, AppIntents.ACTION_RESET_SESSION))
            finish()
        }
    }

    private suspend fun clearCookies() {
        runCatching {
            withTimeoutOrNull(3_000L) {
                suspendCancellableCoroutine { continuation ->
                    CookieManager.getInstance().removeAllCookies {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }
            }
        }
    }

    private fun applySecureFlag(blockScreenshots: Boolean) {
        if (blockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onResume() {
        super.onResume()
        updateBatteryStatus()
        updateNotificationPermissionUi()
    }

    private fun snack(message: String) {
        Snackbar.make(root, message, Snackbar.LENGTH_LONG).show()
    }
}
