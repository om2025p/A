package ir.imana.messenger.outbox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.imana.messenger.di.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SendAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_MESSAGE_ID = "message_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val locator = ServiceLocator.get(context)
                val id = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L)
                if (id > 0) {
                    val message = locator.db.outboxDao().byId(id)
                    if (message != null && message.sendAt <= System.currentTimeMillis()) {
                        locator.outbox.sendNow(id)
                    }
                }
                locator.outbox.sendDue()
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
