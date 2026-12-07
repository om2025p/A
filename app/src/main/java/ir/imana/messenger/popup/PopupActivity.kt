package ir.imana.messenger.popup

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import ir.imana.messenger.MainActivity
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.ui.popup.PopupOverlay
import ir.imana.messenger.ui.theme.ImanaTheme
import ir.imana.messenger.util.CrashLog
import ir.imana.messenger.util.SimUtils
import ir.imana.messenger.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * پاپ‌آپ تمام‌صفحهٔ پیام تازه.
 *
 * چرا Activity و نه پنجرهٔ overlay: اجرای Compose داخل سرویس روی بعضی رام‌ها
 * کرش می‌داد (نبود SavedStateRegistryOwner، رد شدن addView) و کیبورد هم
 * درست باز نمی‌شد. Activity واقعی هر سه مشکل را ندارد و دکمهٔ back هم کار می‌کند.
 * برای باز شدن روی برنامه‌های دیگر به مجوز «نمایش روی برنامه‌های دیگر» نیاز است.
 */
class PopupActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_ADDRESS = "address"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_BODY = "body"
        private const val EXTRA_THREAD_ID = "threadId"
        private const val EXTRA_SUB = "subId"
        private const val EXTRA_CLOSE_SECONDS = "closeSeconds"

        fun canShow(context: Context): Boolean = try {
            Settings.canDrawOverlays(context)
        } catch (_: Throwable) {
            false
        }

        /** true یعنی پاپ‌آپ باز شد؛ false یعنی باید به اعلان پاسخ‌دار تکیه کرد. */
        fun show(
            context: Context,
            address: String,
            name: String?,
            body: String,
            threadId: Long,
            subscriptionId: Int,
            closeSeconds: Int,
        ): Boolean {
            if (!canShow(context)) return false
            val intent = Intent(context, PopupActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                putExtra(EXTRA_ADDRESS, address)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_THREAD_ID, threadId)
                putExtra(EXTRA_SUB, subscriptionId)
                putExtra(EXTRA_CLOSE_SECONDS, closeSeconds)
            }
            return try {
                context.startActivity(intent)
                true
            } catch (error: Throwable) {
                CrashLog.record(context, error, "popup-start")
                false
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var screenReceiver: BroadcastReceiver? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val address = intent.getStringExtra(EXTRA_ADDRESS)
        if (address.isNullOrBlank()) {
            finish()
            return
        }
        if (isDeviceLocked()) {
            finish()
            return
        }
        val name = intent.getStringExtra(EXTRA_NAME)
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, 0L)
        val subscriptionId = intent.getIntExtra(EXTRA_SUB, -1)
        val closeSeconds = intent.getIntExtra(EXTRA_CLOSE_SECONDS, 30)

        watchScreenOff()

        try {
            setContent {
                ImanaTheme {
                    BackHandler { finish() }
                    PopupOverlay(
                        name = name,
                        address = address,
                        body = body,
                        timeLabel = TimeFormat.fullDateTime(System.currentTimeMillis()),
                        closeSeconds = closeSeconds,
                        onSend = { text -> sendReply(address, subscriptionId, text) },
                        onOpen = { openChat(address, threadId) },
                        onDismiss = { finish() },
                    )
                }
            }
        } catch (error: Throwable) {
            CrashLog.record(this, error, "popup-render")
            finish()
        }
    }

    private fun isDeviceLocked(): Boolean = try {
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    } catch (_: Throwable) {
        false
    }

    private fun watchScreenOff() {
        try {
            val receiver = screenOffReceiver
            registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
            screenReceiver = receiver
        } catch (_: Throwable) {
        }
    }

    private fun sendReply(target: String, preferredSub: Int, text: String) {
        scope.launch {
            try {
                val locator = ServiceLocator.get(applicationContext)
                val sub = when {
                    preferredSub >= 0 -> preferredSub
                    else -> {
                        val saved = runCatching { locator.settings.defaultSubscriptionId.first() }
                            .getOrDefault(-1)
                        if (saved >= 0) saved
                        else SimUtils.availableSims(applicationContext).firstOrNull()?.id ?: -1
                    }
                }
                locator.outbox.enqueue(
                    recipients = listOf(target),
                    body = text,
                    subscriptionId = sub,
                    respectDelay = true,
                    allowMultiple = false,
                )
            } catch (error: Throwable) {
                CrashLog.record(applicationContext, error, "popup-reply")
            }
        }
        finish()
    }

    private fun openChat(target: String, threadId: Long) {
        try {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_ADDRESS, target)
                    putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
                },
            )
        } catch (error: Throwable) {
            CrashLog.record(this, error, "popup-open")
        }
        finish()
    }

    override fun onDestroy() {
        try {
            screenReceiver?.let { unregisterReceiver(it) }
        } catch (_: Throwable) {
        }
        screenReceiver = null
        scope.cancel()
        super.onDestroy()
    }
}
