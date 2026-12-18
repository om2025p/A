package dev.openhands.cloud

import android.app.Application
import android.os.Build
import android.util.Log
import android.webkit.WebView
import androidx.appcompat.app.AppCompatDelegate
import dev.openhands.cloud.service.NotificationChannels

class OpenHandsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { WebView.setDataDirectorySuffix("openhands") }
                .onFailure { Log.w(TAG, "Unable to set WebView data directory suffix", it) }
        }
        AppGraph.init(this)
        NotificationChannels.create(this)
    }

    private companion object {
        const val TAG = "OpenHandsApp"
    }
}
