package ir.netpulse.monitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.netpulse.monitor.NetPulseApp
import ir.netpulse.monitor.data.AlertRecord
import ir.netpulse.monitor.data.Plan
import ir.netpulse.monitor.data.UsageRepository
import ir.netpulse.monitor.domain.Analytics
import ir.netpulse.monitor.domain.Anomaly
import ir.netpulse.monitor.domain.AppSlice
import ir.netpulse.monitor.domain.BudgetCalculator
import ir.netpulse.monitor.domain.BudgetPlan
import ir.netpulse.monitor.domain.Forecast
import ir.netpulse.monitor.domain.Forecaster
import ir.netpulse.monitor.domain.Slot
import ir.netpulse.monitor.domain.UsagePoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

data class UiState(
    val loading: Boolean = true,
    val plan: Plan? = null,
    val usedBytes: Long = 0,
    val remainingBytes: Long = 0,
    val ratio: Double = 0.0,
    val daysLeft: Double = 0.0,
    val hourly24: List<Slot> = emptyList(),
    val daily30: List<Slot> = emptyList(),
    val weekly: List<Slot> = emptyList(),
    val monthly: List<Slot> = emptyList(),
    val mobileBytes: Long = 0,
    val wifiBytes: Long = 0,
    val forecast: Forecast? = null,
    val budget: BudgetPlan? = null,
    val anomalies: List<Anomaly> = emptyList(),
    val apps: List<AppSlice> = emptyList(),
    val alerts: List<AlertRecord> = emptyList(),
    val hasAccess: Boolean = false,
    val lastSampleAt: Long = 0,
    val themeMode: String = "system",
    val message: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = NetPulseApp.graph!!
    private val repo: UsageRepository = graph.repository
    private val zone: ZoneId = ZoneId.systemDefault()

    private val _state = MutableStateFlow(UiState(themeMode = graph.prefs.themeMode))
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.activePlanFlow().collect { plans ->
                refresh(plans.firstOrNull())
            }
        }
        viewModelScope.launch {
            repo.recentAlerts().collect { alerts ->
                _state.value = _state.value.copy(alerts = alerts)
            }
        }
    }

    fun refresh(plan: Plan? = _state.value.plan) {
        viewModelScope.launch {
            val current = plan ?: repo.activePlan()
            if (current == null) {
                _state.value = _state.value.copy(loading = false, plan = null)
                return@launch
            }
            val snapshot = withContext(Dispatchers.IO) { buildSnapshot(current) }
            _state.value = snapshot
            repo.alerts(current.id)
        }
    }

    private suspend fun buildSnapshot(plan: Plan): UiState {
        val now = System.currentTimeMillis()
        val from = plan.startAt
        val points: List<UsagePoint> = repo.points(plan.id, from, now)
        val used = points.sumOf { it.bytes }
        val remaining = (plan.totalBytes - used).coerceAtLeast(0)
        val ratio = if (plan.totalBytes > 0) used.toDouble() / plan.totalBytes else 0.0
        val dayStart = Analytics.startOfDay(now, zone)
        val todayUsed = points.filter { it.hourStart >= dayStart }.sumOf { it.bytes }
        val budget = BudgetCalculator.budget(remaining, now, plan.endAt, todayUsed)
        val forecast = Forecaster.forecast(remaining, now, plan.endAt, points)
        val anomalies = ir.netpulse.monitor.domain.AnomalyDetector.detect(points)
        val byNet = Analytics.byNetwork(points)
        val apps = repo.appSlices(plan.id, now - 30L * 86_400_000L, now)
        return UiState(
            loading = false,
            plan = plan,
            usedBytes = used,
            remainingBytes = remaining,
            ratio = ratio,
            daysLeft = ((plan.endAt - now).coerceAtLeast(0)) / 86_400_000.0,
            hourly24 = Analytics.hourly(points, now - 24 * 3_600_000L, now),
            daily30 = Analytics.daily(points, now - 29 * 86_400_000L, now, zone),
            weekly = Analytics.weekly(points, now - 27 * 86_400_000L, now, zone),
            monthly = Analytics.monthly(points, from, now, zone),
            mobileBytes = byNet[0] ?: 0L,
            wifiBytes = byNet[1] ?: 0L,
            forecast = forecast,
            budget = budget,
            anomalies = anomalies,
            apps = apps,
            alerts = _state.value.alerts,
            hasAccess = graph.repository.let { true } && hasAccess(),
            lastSampleAt = graph.prefs.lastSampleAt,
            themeMode = graph.prefs.themeMode,
        )
    }

    private fun hasAccess(): Boolean =
        ir.netpulse.monitor.data.AndroidUsageSource(getApplication()).hasUsageAccess()

    fun sampleNow() {
        viewModelScope.launch {
            val plan = _state.value.plan ?: repo.activePlan() ?: return@launch
            withContext(Dispatchers.IO) { repo.samplePlan(plan) }
            refresh(plan)
        }
    }

    fun createPlan(name: String, totalBytes: Long, days: Int, mobile: Boolean, wifi: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val plan = Plan(
                name = name,
                totalBytes = totalBytes,
                startAt = now,
                endAt = now + days * 86_400_000L,
                trackMobile = mobile,
                trackWifi = wifi,
                active = true,
            )
            val id = graph.db.plans().insert(plan)
            graph.prefs.onboarded = true
            graph.prefs.setLastSample(id, 0, now)
            graph.prefs.setLastSample(id, 1, now)
            refresh(plan.copy(id = id))
        }
    }

    fun setTheme(mode: String) {
        graph.prefs.themeMode = mode
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun showMessage(text: String) {
        _state.value = _state.value.copy(message = text)
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }
}
