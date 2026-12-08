package ir.imana.messenger.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.imana.messenger.di.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** دکمهٔ «بازگردانی» در اعلان مسدودسازی خودکار. */
class UnblockReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_NUMBER = "number"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val number = intent.getStringExtra(EXTRA_NUMBER) ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val locator = ServiceLocator.get(context)
                locator.db.blockedDao().delete(number)
                locator.smsRepo.refresh()
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
