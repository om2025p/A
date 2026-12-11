package app.privatemedia.browser.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

object Net {
    const val UA =
        "Mozilla/5.0 (Linux; Android 13; SM-A125F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private var instance: OkHttpClient? = null

    val client: OkHttpClient
        get() = instance ?: buildClient(cache = null).also { instance = it }

    fun init(context: Context) {
        val cache = Cache(File(context.cacheDir, "http_cache"), 100L * 1024 * 1024)
        instance = buildClient(cache)
    }

    private fun buildClient(cache: Cache?): OkHttpClient =
        OkHttpClient.Builder()
            .apply { if (cache != null) this.cache(cache) }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", UA)
                        .header("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.7")
                        .build()
                )
            }
            .build()

    suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            response.body?.string() ?: ""
        }
    }

    suspend fun bytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            response.body?.bytes() ?: ByteArray(0)
        }
    }

    suspend fun getOrNull(url: String): String? = try {
        get(url)
    } catch (e: Exception) {
        null
    }
}
