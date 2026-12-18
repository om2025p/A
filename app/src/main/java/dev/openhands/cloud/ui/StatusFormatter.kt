package dev.openhands.cloud.ui

import android.content.Context
import dev.openhands.cloud.R
import dev.openhands.cloud.data.NetworkStatus
import dev.openhands.cloud.data.PageStatus
import dev.openhands.cloud.data.SandboxStatus
import dev.openhands.cloud.data.ServiceStatus
import dev.openhands.cloud.data.SessionError
import dev.openhands.cloud.data.Transport
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object StatusFormatter {
    private val persian = Locale("fa", "IR")

    fun network(context: Context, status: NetworkStatus): String = when (status) {
        NetworkStatus.Unknown -> context.getString(R.string.status_unknown)
        NetworkStatus.Offline -> context.getString(R.string.status_offline)
        is NetworkStatus.Limited -> context.getString(
            R.string.status_limited,
        ) + " • " + transport(context, status.transport)
        is NetworkStatus.Online -> context.getString(R.string.status_online) +
            " • " + transport(context, status.transport)
    }

    fun page(context: Context, status: PageStatus): String = when (status) {
        PageStatus.Idle -> context.getString(R.string.page_idle)
        is PageStatus.Loading -> context.getString(R.string.page_loading)
        is PageStatus.Ready -> context.getString(R.string.page_ready)
        is PageStatus.Failed -> context.getString(R.string.page_error)
        PageStatus.RendererLost -> context.getString(R.string.page_renderer_lost)
        PageStatus.RendererUnresponsive -> context.getString(R.string.page_renderer_unresponsive)
    }

    fun sandbox(context: Context, status: SandboxStatus): String = when (status) {
        SandboxStatus.Unknown -> context.getString(R.string.sandbox_unknown)
        SandboxStatus.Healthy -> context.getString(R.string.sandbox_healthy)
        is SandboxStatus.Lost -> context.getString(R.string.sandbox_lost)
        is SandboxStatus.Dismissed -> context.getString(R.string.sandbox_dismissed)
    }

    fun service(context: Context, status: ServiceStatus): String = when (status) {
        ServiceStatus.Stopped -> context.getString(R.string.service_stopped)
        ServiceStatus.Starting -> context.getString(R.string.service_starting)
        ServiceStatus.Disabled -> context.getString(R.string.service_disabled)
        is ServiceStatus.Running -> if (status.keepAwake) {
            context.getString(R.string.service_running_awake)
        } else {
            context.getString(R.string.service_running)
        }
    }

    fun toolbarSubtitle(
        context: Context,
        network: NetworkStatus,
        page: PageStatus,
        sandbox: SandboxStatus,
    ): String {
        if (sandbox is SandboxStatus.Lost) return context.getString(R.string.sandbox_lost)
        if (network is NetworkStatus.Offline) return context.getString(R.string.status_offline)
        if (network is NetworkStatus.Limited) return context.getString(R.string.status_limited)
        return when (page) {
            is PageStatus.Loading -> context.getString(R.string.page_loading)
            is PageStatus.Failed -> context.getString(R.string.page_error)
            PageStatus.RendererLost -> context.getString(R.string.page_renderer_lost)
            PageStatus.RendererUnresponsive -> context.getString(R.string.page_renderer_unresponsive)
            else -> context.getString(R.string.page_ready)
        }
    }

    fun notificationText(
        context: Context,
        network: NetworkStatus,
        page: PageStatus,
        sandbox: SandboxStatus,
        taskRemoved: Boolean,
    ): String {
        if (taskRemoved) return context.getString(R.string.notification_text_task_removed)
        if (sandbox is SandboxStatus.Lost) return context.getString(R.string.notification_text_sandbox)
        if (network is NetworkStatus.Offline) return context.getString(R.string.notification_text_offline)
        if (network is NetworkStatus.Limited) return context.getString(R.string.notification_text_limited)
        return when (page) {
            PageStatus.RendererLost -> context.getString(R.string.notification_text_renderer)
            is PageStatus.Failed -> context.getString(R.string.notification_text_error)
            is PageStatus.Loading -> context.getString(R.string.notification_text_loading)
            else -> context.getString(R.string.notification_text_ready)
        }
    }

    fun errorTitle(context: Context, error: SessionError): String = when (error) {
        SessionError.Offline -> context.getString(R.string.error_offline_title)
        SessionError.Dns -> context.getString(R.string.error_dns_title)
        SessionError.Timeout -> context.getString(R.string.error_timeout_title)
        SessionError.Ssl -> context.getString(R.string.error_ssl_title)
        is SessionError.Http -> context.getString(R.string.error_http_title)
        SessionError.Renderer -> context.getString(R.string.error_renderer_title)
        SessionError.BlockedBySafeBrowsing -> context.getString(R.string.error_safebrowsing_title)
        is SessionError.Network -> context.getString(R.string.error_network_title)
        is SessionError.Unknown -> context.getString(R.string.error_unknown_title)
    }

    fun errorBody(context: Context, error: SessionError): String = when (error) {
        SessionError.Offline -> context.getString(R.string.error_offline_body)
        SessionError.Dns -> context.getString(R.string.error_dns_body)
        SessionError.Timeout -> context.getString(R.string.error_timeout_body)
        SessionError.Ssl -> context.getString(R.string.error_ssl_body)
        is SessionError.Http -> context.getString(R.string.error_http_body, error.status)
        SessionError.Renderer -> context.getString(R.string.error_renderer_body)
        SessionError.BlockedBySafeBrowsing -> context.getString(R.string.error_safebrowsing_body)
        is SessionError.Network -> context.getString(
            R.string.error_network_body,
            error.description.ifBlank { context.getString(R.string.error_network_title) },
            error.code,
        )
        is SessionError.Unknown -> context.getString(
            R.string.error_unknown_body,
            error.description.ifBlank { context.getString(R.string.error_unknown_title) },
            error.code,
        )
    }

    fun savedAt(context: Context, millis: Long?): String {
        if (millis == null || millis <= 0L) return context.getString(R.string.settings_status_never)
        return try {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, persian)
                .format(Date(millis))
        } catch (_: Exception) {
            DateFormat.getDateTimeInstance().format(Date(millis))
        }
    }

    private fun transport(context: Context, transport: Transport): String = when (transport) {
        Transport.WIFI -> context.getString(R.string.network_wifi)
        Transport.CELLULAR -> context.getString(R.string.network_cellular)
        Transport.ETHERNET -> context.getString(R.string.network_ethernet)
        Transport.VPN -> context.getString(R.string.network_vpn)
        Transport.OTHER -> context.getString(R.string.network_other)
    }
}
