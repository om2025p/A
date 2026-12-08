package ir.imana.messenger

import android.app.Application
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.CrashLog
import ir.imana.messenger.util.Notifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ImanaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        ServiceLocator.init(this)
        Notifications.ensureChannels(this)
        ServiceLocator.appScope.launch {
            runCatching { ServiceLocator.outbox.recover() }
        }
        ServiceLocator.appScope.launch {
            if (!ServiceLocator.settings.spamScanDone.first()) {
                runCatching { ServiceLocator.spamBlocker.scanExisting() }
                ServiceLocator.settings.markSpamScanDone()
            }
        }
    }
}
