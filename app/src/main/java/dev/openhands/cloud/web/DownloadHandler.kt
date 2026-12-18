package dev.openhands.cloud.web

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import java.util.Locale

data class DownloadRequest(
    val url: String,
    val userAgent: String?,
    val contentDisposition: String?,
    val mimeType: String?,
    val contentLength: Long,
)

object DownloadHandler {
    fun requiresLegacyStoragePermission(): Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P

    fun enqueue(context: Context, request: DownloadRequest): Boolean {
        if (!OpenHandsUrls.isHttps(request.url)) return false
        return try {
            val fileName = safeFileName(request.contentDisposition, request.url)
            val downloadRequest = DownloadManager.Request(Uri.parse(request.url)).apply {
                setTitle(fileName)
                setDescription("OpenHands Cloud")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                request.mimeType?.takeIf { it.isNotBlank() }?.let { setMimeType(it) }
                request.userAgent?.takeIf { it.isNotBlank() }?.let {
                    addRequestHeader("User-Agent", it)
                }
                if (OpenHandsUrls.isOpenHandsHost(OpenHandsUrls.hostOf(request.url))) {
                    CookieManager.getInstance().getCookie(request.url)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { addRequestHeader("Cookie", it) }
                    addRequestHeader("Referer", OpenHandsUrls.BASE_URL)
                }
            }
            val manager = context.getSystemService(DownloadManager::class.java) ?: return false
            manager.enqueue(downloadRequest)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun safeFileName(contentDisposition: String?, url: String): String {
        val fromHeader = contentDisposition
            ?.split(';')
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("filename*=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.substringAfter("''", "")
            ?.let { Uri.decode(it.trim().trim('"')) }
            ?: contentDisposition
                ?.split(';')
                ?.map { it.trim() }
                ?.firstOrNull { it.startsWith("filename=", ignoreCase = true) }
                ?.substringAfter('=')
                ?.trim()
                ?.trim('"')
        val fromUrl = Uri.parse(url).lastPathSegment
        val raw = fromHeader?.takeIf { it.isNotBlank() } ?: fromUrl ?: "openhands-download"
        val cleaned = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*]"), "_")
            .trim()
            .trim('.')
            .take(120)
        return cleaned.ifBlank { "openhands-download" }
    }

    fun describe(request: DownloadRequest): String =
        safeFileName(request.contentDisposition, request.url).lowercase(Locale.ROOT)
}
