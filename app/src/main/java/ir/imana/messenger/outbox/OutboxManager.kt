package ir.imana.messenger.outbox

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import ir.imana.messenger.data.SettingsRepository
import ir.imana.messenger.data.SmsRepository
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.OutboxMessage
import ir.imana.messenger.data.db.OutboxPart
import ir.imana.messenger.data.model.OutboxState
import ir.imana.messenger.sms.GsmUtils
import ir.imana.messenger.sms.SmsSender
import ir.imana.messenger.util.Notifications
import ir.imana.messenger.util.PhoneNumbers
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first

class OutboxManager(
    private val context: Context,
    private val db: ImanaDatabase,
    private val settings: SettingsRepository,
    private val sender: SmsSender,
    private val smsRepo: SmsRepository,
    private val scope: CoroutineScope,
) {

    private val dao = db.outboxDao()

    suspend fun enqueue(
        recipients: List<String>,
        body: String,
        subscriptionId: Int,
        respectDelay: Boolean = true,
        allowMultiple: Boolean = false,
        session: ChatSession? = null,
        sendAt: Long? = null,
    ): EnqueueResult {
        val decision = session?.validate(recipients)
            ?: SendPolicy.evaluate(recipients, allowMultiple)
        val targets = when (decision) {
            is SendPolicy.Decision.Rejected -> return EnqueueResult.Rejected(decision.reason)
            is SendPolicy.Decision.Allowed -> decision.recipients
        }
        if (body.isBlank()) return EnqueueResult.Rejected("متن پیام خالی است")

        val now = System.currentTimeMillis()
        val scheduledAt = when {
            sendAt == null -> null
            SchedulePolicy.validate(sendAt, now) is SchedulePolicy.Result.Ok -> sendAt
            else -> {
                val reason = (SchedulePolicy.validate(sendAt, now) as SchedulePolicy.Result.Rejected).reason
                return EnqueueResult.Rejected(reason)
            }
        }

        val delaySeconds = if (scheduledAt == null && respectDelay) settings.undoDelayOnce() else 0
        val batchId = UUID.randomUUID().toString()
        val segments = GsmUtils.analyze(body)

        targets.forEach { address ->
            val id = dao.insertMessage(
                OutboxMessage(
                    recipients = address,
                    batchId = batchId,
                    body = body,
                    subscriptionId = subscriptionId,
                    threadId = PhoneNumbers.threadIdFor(context, address),
                    partsTotal = segments.count,
                    encoding = segments.encoding.name,
                    createdAt = now,
                    sendAt = scheduledAt ?: (now + delaySeconds * 1000L),
                    scheduled = scheduledAt != null,
                )
            )
            dao.insertParts(List(segments.count) { OutboxPart(id, it) })
        }

        smsRepo.refresh()

        if (scheduledAt != null) {
            dao.active().filter { it.batchId == batchId }.forEach { armAlarm(it) }
        } else if (delaySeconds <= 0) {
            sendDue()
        } else {
            dao.active().filter { it.batchId == batchId }.forEach { armAlarm(it) }
            UndoSendService.start(context)
        }
        return EnqueueResult.Success(batchId)
    }

    /**
     * لغو ارسال، متن را دور نمی‌ریزد: به‌عنوان پیش‌نویس همان گفتگو برمی‌گردد تا
     * کاربر بتواند ویرایش یا دوباره ارسال کند.
     *
     * یک دسته یک ردیف برای هر گیرنده دارد، پس پیش‌نویس باید برای همهٔ آن‌ها ذخیره
     * شود؛ پیش‌تر فقط ردیف اول ذخیره می‌شد و در ارسال گروهی متن گم می‌شد.
     *
     * @return متن برگشته، یا null وقتی چیزی برای برگرداندن نبود.
     */
    suspend fun cancelBatch(batchId: String): String? {
        val body = restoreDraft(dao.active().filter { it.batchId == batchId })
        dao.cancelBatch(batchId)
        smsRepo.refresh()
        stopServiceIfIdle()
        return body
    }

    /**
     * متن یک ارسال لغوشده را زیر نام همهٔ گیرندگانش ذخیره می‌کند.
     *
     * @return همان متن، تا فراخوان بتواند فوراً در کادر بنویسد.
     */
    private suspend fun restoreDraft(messages: List<OutboxMessage>): String? {
        val body = messages.firstOrNull { it.body.isNotBlank() }?.body ?: return null
        messages.map { it.recipients }.distinct().forEach { settings.saveDraft(it, body) }
        return body
    }

    suspend fun sendDue() {
        dao.due(System.currentTimeMillis()).forEach { sendNow(it.id) }
    }

    suspend fun sendNow(id: Long) {
        val claimed = dao.claim(id, OutboxState.SENDING)
        if (claimed == 0) return

        val message = dao.byId(id) ?: return
        if (message.insertedIntoProvider && message.providerId != null) return
        val deliveryReports = settings.deliveryReportsEnabled.first()
        val outcome = sender.send(message, deliveryReports)

        if (!outcome.accepted) {
            dao.finish(id, OutboxState.FAILED, outcome.error)
            Notifications.showFailure(context, message.recipients, outcome.error)
            smsRepo.refresh()
            return
        }

        if (outcome.parts > 0 && outcome.parts != message.partsTotal) {
            dao.setPartsTotal(id, outcome.parts)
            dao.insertParts(List(outcome.parts) { OutboxPart(id, it) })
        }

        if (!message.insertedIntoProvider) {
            val providerId = smsRepo.insertOutgoing(
                address = message.recipients,
                body = message.body,
                date = message.createdAt,
                subscriptionId = message.subscriptionId,
            )
            if (providerId != null) dao.setProviderId(id, providerId)
        }
        smsRepo.refresh()
    }

    suspend fun refreshState(messageId: Long) {
        val message = dao.byId(messageId) ?: return
        val parts = dao.parts(messageId)
        if (parts.isEmpty()) return

        val sent = parts.count { it.sent }
        val delivered = parts.count { it.delivered }
        val errors = parts.mapNotNull { it.errorCode }

        val state = when {
            errors.isNotEmpty() && sent < parts.size ->
                if (sent > 0) OutboxState.PARTIAL else OutboxState.FAILED

            delivered == parts.size -> OutboxState.DELIVERED
            sent == parts.size -> OutboxState.SENT
            else -> OutboxState.SENDING
        }

        val errorText = errors.firstOrNull()?.let { describeError(it) }
        dao.finish(messageId, state, errorText)

        if (state == OutboxState.FAILED || state == OutboxState.PARTIAL) {
            Notifications.showFailure(context, message.recipients, errorText)
        }

        message.providerId?.let { providerId ->
            val providerStatus = when (state) {
                OutboxState.DELIVERED, OutboxState.SENT -> Telephony.Sms.STATUS_COMPLETE
                OutboxState.FAILED, OutboxState.PARTIAL -> Telephony.Sms.STATUS_FAILED
                else -> Telephony.Sms.STATUS_PENDING
            }
            smsRepo.updateProviderStatus(providerId, providerStatus)
        }

        smsRepo.refresh()
        stopServiceIfIdle()
    }

    suspend fun recover() {
        val now = System.currentTimeMillis()
        dao.active().forEach { message ->
            if (message.sendAt <= now) sendNow(message.id) else armAlarm(message)
        }
        dao.purgeCancelled(now - 7L * 24 * 60 * 60 * 1000)
    }

    private suspend fun stopServiceIfIdle() {
        if (dao.active().none { !it.scheduled }) UndoSendService.stop(context)
    }

    /**
     * لغو زمان‌بندی هم متن را نگه می‌دارد؛ پیش‌تر پیام کامل پاک می‌شد.
     */
    suspend fun cancelScheduled(messageId: Long): String? {
        val message = dao.byId(messageId) ?: return null
        if (!message.scheduled) return null
        val body = restoreDraft(dao.active().filter { it.batchId == message.batchId })
            ?: message.body.takeIf { it.isNotBlank() }
        dao.cancelBatch(message.batchId)
        smsRepo.refresh()
        return body
    }

    private fun armAlarm(message: OutboxMessage) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, SendAlarmReceiver::class.java).apply {
            putExtra(SendAlarmReceiver.EXTRA_MESSAGE_ID, message.id)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getBroadcast(context, message.id.toInt(), intent, flags)
        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
            if (canExact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.sendAt, pi)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.sendAt, pi)
            }
        } catch (_: SecurityException) {
            try {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.sendAt, pi)
            } catch (_: Throwable) {
            }
        } catch (_: Throwable) {
        }
    }

    private fun describeError(code: Int): String = when (code) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "خطای عمومی شبکه"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "عدم پوشش شبکه"
        SmsManager.RESULT_ERROR_NULL_PDU -> "خطای داده پیام"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "بی‌سیم خاموش است"
        else -> "خطای ارسال (کد ${PhoneNumbers.toPersianDigits(code.toString())})"
    }
}
