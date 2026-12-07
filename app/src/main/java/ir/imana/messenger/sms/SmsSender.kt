package ir.imana.messenger.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import ir.imana.messenger.data.db.OutboxMessage

class SmsSender(private val context: Context) {

    companion object {
        const val ACTION_SENT = "ir.imana.messenger.action.SMS_SENT"
        const val ACTION_DELIVERED = "ir.imana.messenger.action.SMS_DELIVERED"
        const val EXTRA_MESSAGE_ID = "message_id"
        const val EXTRA_PART_INDEX = "part_index"
    }

    data class Outcome(
        val accepted: Boolean,
        val error: String? = null,
        val parts: Int = 0,
    )

    fun send(message: OutboxMessage, deliveryReports: Boolean): Outcome {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return Outcome(false, "مجوز ارسال پیامک داده نشده است")
        }

        val telephony = context.getSystemService(TelephonyManager::class.java)
            ?: return Outcome(false, "سرویس تلفنی در دسترس نیست")

        if (telephony.simState != TelephonyManager.SIM_STATE_READY) {
            return Outcome(false, "سیم‌کارت آماده نیست")
        }

        val manager = resolveManager(message.subscriptionId)
            ?: return Outcome(false, "سرویس پیامک در دسترس نیست")

        val parts: ArrayList<String> = try {
            manager.divideMessage(message.body)
        } catch (t: Throwable) {
            return Outcome(false, "خطا در آماده‌سازی پیام")
        }

        if (parts.isEmpty()) return Outcome(false, "متن پیام خالی است")

        val sentIntents = ArrayList<PendingIntent>(parts.size)
        val deliveryIntents = ArrayList<PendingIntent>(parts.size)
        parts.indices.forEach { index ->
            sentIntents.add(pendingIntent(ACTION_SENT, message.id, index, requestCode(message.id, index)))
            if (deliveryReports) {
                deliveryIntents.add(
                    pendingIntent(ACTION_DELIVERED, message.id, index, requestCode(message.id, 500 + index))
                )
            }
        }

        return try {
            if (parts.size == 1) {
                manager.sendTextMessage(
                    message.recipients,
                    null,
                    message.body,
                    sentIntents[0],
                    deliveryIntents.firstOrNull(),
                )
            } else {
                manager.sendMultipartTextMessage(
                    message.recipients,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents.ifEmpty { null },
                )
            }
            Outcome(true, null, parts.size)
        } catch (t: Throwable) {
            Outcome(false, t.message ?: "خطای نامشخص در ارسال", parts.size)
        }
    }

    private fun requestCode(messageId: Long, index: Int): Int =
        ((messageId % 20000L) * 1000L + index).toInt()

    private fun pendingIntent(
        action: String,
        messageId: Long,
        partIndex: Int,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_PART_INDEX, partIndex)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags = flags or PendingIntent.FLAG_MUTABLE
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun resolveManager(subscriptionId: Int): SmsManager? = try {
        val base = context.getSystemService(SmsManager::class.java)
        when {
            base == null -> null
            subscriptionId > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                base.createForSubscriptionId(subscriptionId)
            subscriptionId > 0 -> SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            else -> base
        }
    } catch (t: Throwable) {
        null
    }
}
