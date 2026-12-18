package dev.openhands.cloud.ui

import android.content.Context
import android.content.Intent
import dev.openhands.cloud.MainActivity
import java.util.UUID

object AppIntents {
    const val ACTION_OPEN = "dev.openhands.cloud.action.OPEN"
    const val ACTION_RELOAD = "dev.openhands.cloud.action.RELOAD"
    const val ACTION_RECOVER = "dev.openhands.cloud.action.RECOVER"
    const val ACTION_CONVERSATIONS = "dev.openhands.cloud.action.CONVERSATIONS"
    const val ACTION_SAVE_SNAPSHOT = "dev.openhands.cloud.action.SAVE_SNAPSHOT"
    const val ACTION_RESET_SESSION = "dev.openhands.cloud.action.RESET_SESSION"
    const val EXTRA_URL = "dev.openhands.cloud.extra.URL"
    const val EXTRA_INTERNAL = "dev.openhands.cloud.extra.INTERNAL"

    private const val PREFS = "app_intents"
    private const val KEY_TOKEN = "internal_token"

    fun main(
        context: Context,
        action: String = ACTION_OPEN,
        url: String? = null,
    ): Intent = Intent(context, MainActivity::class.java).apply {
        this.action = action
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        putExtra(EXTRA_INTERNAL, internalToken(context))
        if (!url.isNullOrBlank()) putExtra(EXTRA_URL, url)
    }

    fun isInternal(context: Context, intent: Intent?): Boolean =
        intent?.getStringExtra(EXTRA_INTERNAL) == internalToken(context)

    @Synchronized
    fun internalToken(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_TOKEN, null)?.let { return it }
        val token = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_TOKEN, token).apply()
        return token
    }
}
