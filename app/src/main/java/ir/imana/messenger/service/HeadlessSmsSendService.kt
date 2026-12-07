package ir.imana.messenger.service

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * سرویس لازم برای نقش «اپ پیامک پیش‌فرض».
 * ارسال واقعی از رابط کاربری برنامه انجام می‌شود.
 */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
