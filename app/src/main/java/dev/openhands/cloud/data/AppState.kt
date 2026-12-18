package dev.openhands.cloud.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Transport { WIFI, CELLULAR, ETHERNET, VPN, OTHER }

sealed interface NetworkStatus {
    data object Unknown : NetworkStatus
    data object Offline : NetworkStatus
    data class Online(val transport: Transport, val validated: Boolean) : NetworkStatus
    data class Limited(val transport: Transport) : NetworkStatus

    val isUsable: Boolean
        get() = this is Online && validated
}

sealed interface SessionError {
    val retryable: Boolean

    data object Offline : SessionError {
        override val retryable = true
    }

    data class Network(val code: Int, val description: String) : SessionError {
        override val retryable = true
    }

    data object Timeout : SessionError {
        override val retryable = true
    }

    data object Dns : SessionError {
        override val retryable = true
    }

    data object Ssl : SessionError {
        override val retryable = false
    }

    data class Http(val status: Int) : SessionError {
        override val retryable = status >= 500 || status == 429 || status == 408
    }

    data object Renderer : SessionError {
        override val retryable = true
    }

    data object BlockedBySafeBrowsing : SessionError {
        override val retryable = false
    }

    data class Unknown(val code: Int, val description: String) : SessionError {
        override val retryable = true
    }
}

sealed interface PageStatus {
    data object Idle : PageStatus
    data class Loading(val url: String, val progress: Int = 0) : PageStatus
    data class Ready(val url: String) : PageStatus
    data class Failed(val url: String?, val error: SessionError) : PageStatus
    data object RendererLost : PageStatus
    data object RendererUnresponsive : PageStatus
}

sealed interface SandboxStatus {
    data object Unknown : SandboxStatus
    data object Healthy : SandboxStatus
    data class Lost(
        val url: String,
        val evidence: String,
        val detectedAt: Long,
        val source: String,
    ) : SandboxStatus
    data class Dismissed(val url: String, val detectedAt: Long) : SandboxStatus
}

sealed interface ServiceStatus {
    data object Stopped : ServiceStatus
    data object Starting : ServiceStatus
    data class Running(val keepAwake: Boolean, val taskRemoved: Boolean = false) : ServiceStatus
    data object Disabled : ServiceStatus
}

class AppStateBus {
    val connectivity = MutableStateFlow<NetworkStatus>(NetworkStatus.Unknown)
    val page = MutableStateFlow<PageStatus>(PageStatus.Idle)
    val sandbox = MutableStateFlow<SandboxStatus>(SandboxStatus.Unknown)
    val service = MutableStateFlow<ServiceStatus>(ServiceStatus.Stopped)
    val currentUrl = MutableStateFlow<String?>(null)
    val currentTitle = MutableStateFlow<String?>(null)
    val lastSavedAt = MutableStateFlow<Long?>(null)
    val notificationEnabled = MutableStateFlow(true)

    fun snapshotSummary(): String =
        "network=${connectivity.value::class.simpleName} page=${page.value::class.simpleName} " +
            "sandbox=${sandbox.value::class.simpleName} service=${service.value::class.simpleName}"

    fun resetPage() {
        page.value = PageStatus.Idle
        sandbox.value = SandboxStatus.Unknown
        currentUrl.value = null
        currentTitle.value = null
        lastSavedAt.value = null
    }

    fun asStateFlows(): List<StateFlow<*>> = listOf(
        connectivity.asStateFlow(),
        page.asStateFlow(),
        sandbox.asStateFlow(),
        service.asStateFlow(),
        currentUrl.asStateFlow(),
        currentTitle.asStateFlow(),
        lastSavedAt.asStateFlow(),
        notificationEnabled.asStateFlow(),
    )
}
