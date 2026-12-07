package ir.imana.messenger.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.imana.messenger.di.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(SmsSender.EXTRA_MESSAGE_ID, -1L)
        val partIndex = intent.getIntExtra(SmsSender.EXTRA_PART_INDEX, -1)
        val action = intent.action
        val rc = resultCode
        if (messageId <= 0 || partIndex < 0 || action == null) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val locator = ServiceLocator.get(context)
                val dao = locator.db.outboxDao()
                when (action) {
                    SmsSender.ACTION_SENT ->
                        dao.markPartSent(messageId, partIndex, rc == Activity.RESULT_OK, if (rc == Activity.RESULT_OK) null else rc)

                    SmsSender.ACTION_DELIVERED ->
                        dao.markPartDelivered(messageId, partIndex, rc == Activity.RESULT_OK)
                }
                locator.outbox.refreshState(messageId)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
