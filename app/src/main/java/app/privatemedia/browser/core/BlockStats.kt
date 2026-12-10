package app.privatemedia.browser.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

object BlockStats {
    private lateinit var sp: SharedPreferences

    private val _ads = MutableStateFlow(0L)
    private val _trackers = MutableStateFlow(0L)
    private val _popups = MutableStateFlow(0L)

    val ads: StateFlow<Long> = _ads
    val trackers: StateFlow<Long> = _trackers
    val popups: StateFlow<Long> = _popups

    fun init(context: Context) {
        sp = context.getSharedPreferences("pmb_stats", Context.MODE_PRIVATE)
        _ads.value = sp.getLong("ads", 0)
        _trackers.value = sp.getLong("trackers", 0)
        _popups.value = sp.getLong("popups", 0)
    }

    fun add(kind: BlockKind) {
        when (kind) {
            BlockKind.AD -> {
                _ads.update { it + 1 }
                sp.edit().putLong("ads", _ads.value).apply()
            }
            BlockKind.TRACKER -> {
                _trackers.update { it + 1 }
                sp.edit().putLong("trackers", _trackers.value).apply()
            }
        }
    }

    fun addPopup() {
        _popups.update { it + 1 }
        sp.edit().putLong("popups", _popups.value).apply()
    }

    fun setAll(ads: Long, trackers: Long, popups: Long) {
        _ads.value = ads.coerceAtLeast(0)
        _trackers.value = trackers.coerceAtLeast(0)
        _popups.value = popups.coerceAtLeast(0)
        sp.edit()
            .putLong("ads", _ads.value)
            .putLong("trackers", _trackers.value)
            .putLong("popups", _popups.value)
            .apply()
    }

    fun reset() {
        _ads.value = 0
        _trackers.value = 0
        _popups.value = 0
        sp.edit().clear().apply()
    }
}
