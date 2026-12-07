package ir.imana.messenger.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.SimUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * پاسخ سریع از روی اعلان. پیام بدون تأخیر «زمان پشیمانی» ارسال می‌شود،
 * چون کاربر خودش متن را نوشته و تأیید کرده است.
 */
class ReplyReceiver : BroadcastReceiver() {

    companion object {
        const val KEY_REPLY = "imana_reply"
        const val EXTRA_ADDRESS = "reply_address"
        const val EXTRA_THREAD_ID = "reply_thread_id"
        const val EXTRA_NOTIFICATION_ID = "reply_notification_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val text = results.getCharSequence(KEY_REPLY)?.toString()?.trim().orEmpty()
        val address = intent.getStringExtra(EXTRA_ADDRESS) ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        if (text.isEmpty()) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val locator = ServiceLocator.get(context)
                locator.outbox.enqueue(
                    recipients = listOf(address),
                    body = text,
                    subscriptionId = SimUtils.defaultSmsSubscriptionId(context),
                    respectDelay = false,
                    allowMultiple = false,
                )
                locator.smsRepo.refresh()
            } catch (_: Throwable) {
            } finally {
                try {
                    if (notificationId != 0) {
                        NotificationManagerCompat.from(context).cancel(notificationId)
                    }
                } catch (_: Throwable) {
                }
                pending.finish()
            }
        }
    }
}
