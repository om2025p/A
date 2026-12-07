package ir.imana.messenger.outbox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            WorkManager.getInstance(context)
                .enqueue(OneTimeWorkRequestBuilder<RecoveryWorker>().build())
        } catch (_: Throwable) {
        }
    }
}
