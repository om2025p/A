package ir.netpulse.monitor.data

import android.content.Context
import androidx.core.content.edit

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("netpulse", Context.MODE_PRIVATE)

    var themeMode: String
        get() = sp.getString("theme", "system") ?: "system"
        set(value) = sp.edit { putString("theme", value) }

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(value) = sp.edit { putBoolean("onboarded", value) }

    var lastSampleAt: Long
        get() = sp.getLong("last_sample", 0L)
        set(value) = sp.edit { putLong("last_sample", value) }

    fun lastSample(planId: Long, net: Int): Long = sp.getLong("last_${planId}_$net", 0L)

    fun setLastSample(planId: Long, net: Int, value: Long) = sp.edit { putLong("last_${planId}_$net", value) }

    fun lastCumulative(planId: Long, net: Int): Long = sp.getLong("cum_${planId}_$net", -1L)

    fun setCumulative(planId: Long, net: Int, value: Long) = sp.edit { putLong("cum_${planId}_$net", value) }
}
