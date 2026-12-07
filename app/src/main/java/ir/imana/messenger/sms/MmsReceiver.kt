package ir.imana.messenger.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * گیرنده لازم برای نقش «اپ پیامک پیش‌فرض» در اندروید.
 * این نسخه از ایمانا فقط SMS را پشتیبانی می‌کند و محتوای MMS را ذخیره نمی‌کند.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // MMS در این نسخه پشتیبانی نمی‌شود.
    }
}
