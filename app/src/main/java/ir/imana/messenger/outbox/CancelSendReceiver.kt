package ir.imana.messenger.outbox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.imana.messenger.di.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CancelSendReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_BATCH_ID = "batch_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val batchId = intent.getStringExtra(EXTRA_BATCH_ID) ?: return
        if (batchId.isEmpty()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ServiceLocator.get(context).outbox.cancelBatch(batchId)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
