package ir.imana.messenger.di

import android.content.Context
import ir.imana.messenger.data.ContactsRepository
import ir.imana.messenger.data.SettingsRepository
import ir.imana.messenger.data.SmsRepository
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.outbox.OutboxManager
import ir.imana.messenger.sms.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

object ServiceLocator {

    private lateinit var appContext: Context

    val appScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    val db: ImanaDatabase by lazy { ImanaDatabase.get(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
    val contacts: ContactsRepository by lazy { ContactsRepository(appContext) }
    val smsRepo: SmsRepository by lazy {
        SmsRepository(appContext, contacts, db.outboxDao(), db.threadFlagDao(), db.blockedDao())
    }
    val sender: SmsSender by lazy { SmsSender(appContext) }
    val outbox: OutboxManager by lazy {
        OutboxManager(appContext, db, settings, sender, smsRepo, appScope)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun get(context: Context): ServiceLocator {
        init(context)
        return this
    }
}
