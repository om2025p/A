package ir.imana.messenger.di

import android.content.Context
import ir.imana.messenger.data.ContactsRepository
import ir.imana.messenger.data.SettingsRepository
import ir.imana.messenger.data.SmsRepository
import ir.imana.messenger.data.SmsSync
import ir.imana.messenger.data.SpamBlocker
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.outbox.OutboxManager
import ir.imana.messenger.sms.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object ServiceLocator {

    private lateinit var appContext: Context

    val appScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    val db: ImanaDatabase by lazy { ImanaDatabase.get(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
    val contacts: ContactsRepository by lazy { ContactsRepository(appContext, db.contactNameDao()) }
    val smsRepo: SmsRepository by lazy {
        SmsRepository(appContext, contacts, db.outboxDao(), db.threadFlagDao(), db.blockedDao(), db.messageDao(), db.trashDao(), SmsSync(appContext, db.messageDao()), appScope)
    }
    val spamBlocker: SpamBlocker by lazy { SpamBlocker(appContext, db, settings, smsRepo) }
    val sender: SmsSender by lazy { SmsSender(appContext) }
    val outbox: OutboxManager by lazy {
        OutboxManager(appContext, db, settings, sender, smsRepo, appScope)
    }

    private var warmedUp = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!warmedUp) {
            warmedUp = true
            appScope.launch { contacts.ensureCache() }
            appScope.launch { smsRepo.runSync() }
        }
    }

    fun get(context: Context): ServiceLocator {
        init(context)
        return this
    }
}
