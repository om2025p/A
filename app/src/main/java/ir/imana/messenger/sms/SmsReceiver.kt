package ir.imana.messenger.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.popup.PopupRouter
import ir.imana.messenger.util.Notifications
import ir.imana.messenger.ui.ActiveChat
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val messages = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (_: Throwable) {
            null
        } ?: return
        if (messages.isEmpty()) return

        val subscriptionId = intent.getIntExtra("subscription", -1)
            .takeIf { it > 0 } ?: intent.getIntExtra("subId", -1)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val locator = ServiceLocator.get(context)
                val grouped = LinkedHashMap<String, StringBuilder>()

                messages.forEach { sms ->
                    val address = sms.originatingAddress
                        ?: sms.displayOriginatingAddress
                        ?: return@forEach
                    grouped.getOrPut(address) { StringBuilder() }
                        .append(sms.messageBody ?: "")
                }

                val notificationsEnabled = locator.settings.notificationsEnabled.first()
                val noticeTimeout = locator.settings.messageNoticeTimeout.first()

                grouped.forEach { (address, bodyBuilder) ->
                    if (locator.smsRepo.isBlocked(address)) return@forEach
                    val body = bodyBuilder.toString()
                    // تبلیغ با الگوی «لغو ۱۱» و بدون کلیدواژهٔ سپر: نه ذخیره، نه اعلان.
                    if (locator.spamBlocker.handleIncoming(address, body)) return@forEach
                    val date = System.currentTimeMillis()
                    locator.smsRepo.insertIncoming(address, body, date, subscriptionId)

                    val name = locator.contacts.nameFor(address)
                    val threadId = PhoneNumbers.threadIdFor(context, address) ?: 0L
                    // اعلان خاموش: پیام ذخیره می‌شود ولی پاپ‌آپ و اعلان نمی‌آید.
                    if (locator.smsRepo.isMuted(threadId)) return@forEach
                    // گفتگو باز و در پیش‌زمینه است: پیام همان‌جا دیده می‌شود،
                    // پس نه پاپ‌آپ لازم است نه اعلان.
                    if (ActiveChat.isShowing(threadId, address)) {
                        locator.smsRepo.markThreadRead(threadId)
                        return@forEach
                    }
                    val popupShown = PopupRouter.handleIncoming(
                        context = context,
                        address = address,
                        name = name,
                        body = body,
                        threadId = threadId,
                        subscriptionId = subscriptionId,
                    )
                    if (notificationsEnabled) {
                        // پاپ‌آپ ممکن است توسط رام بی‌صدا رد شود؛ اعلان بی‌صدا در سایه می‌ماند.
                        Notifications.showIncoming(
                            context = context,
                            address = address,
                            name = name,
                            body = body,
                            threadId = threadId,
                            quiet = popupShown,
                            timeoutSeconds = noticeTimeout,
                        )
                    }
                }
                locator.smsRepo.refresh()
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
