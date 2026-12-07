package ir.imana.messenger

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.ui.ImanaApp
import ir.imana.messenger.ui.NavigationBus
import ir.imana.messenger.util.Notifications
import ir.imana.messenger.ui.theme.ImanaTheme
import ir.imana.messenger.util.PhoneNumbers

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_BODY = "extra_body"
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestMissingPermissions()

        handleIntent(intent)

        setContent {
            val themeMode by ServiceLocator.settings.themeMode.collectAsState(initial = "system")
            val dark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            ImanaTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ImanaApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(incoming: Intent?) {
        if (incoming == null) return

        val parsed = parseSendTo(incoming)
        if (parsed != null) {
            NavigationBus.openChat(0L, parsed.first, parsed.second)
            return
        }

        val threadId = incoming.getLongExtra(EXTRA_THREAD_ID, -1L).takeIf { it > 0 } ?: 0L
        val address = incoming.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val body = incoming.getStringExtra(EXTRA_BODY)
        if (threadId > 0L || address.isNotBlank()) {
            NavigationBus.openChat(threadId, address, body)
            if (threadId > 0L) Notifications.cancelForThread(this, threadId, address)
        }
    }

    private fun requestMissingPermissions() {
        val needed = mutableListOf(
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_CONTACTS,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    private fun parseSendTo(intent: Intent?): Pair<String, String?>? {
        if (intent == null) return null
        if (intent.action != Intent.ACTION_SENDTO && intent.action != Intent.ACTION_VIEW) return null
        val data: Uri = intent.data ?: return null
        val scheme = data.scheme ?: return null
        if (scheme != "sms" && scheme != "smsto") return null
        val address = data.schemeSpecificPart
            ?.substringBefore('?')
            ?.let { PhoneNumbers.canonical(it) }
            ?.takeIf { it.isNotEmpty() }
        val body = data.getQueryParameter("body")
        return address?.let { it to body }
    }
}
