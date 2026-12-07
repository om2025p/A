package ir.imana.messenger

import android.app.Application
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.Notifications
import kotlinx.coroutines.launch

class ImanaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        Notifications.ensureChannels(this)
        ServiceLocator.appScope.launch {
            runCatching { ServiceLocator.outbox.recover() }
        }
    }
}
