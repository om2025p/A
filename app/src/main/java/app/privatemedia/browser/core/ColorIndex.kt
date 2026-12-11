package app.privatemedia.browser.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

enum class ColorBucket(val key: String, val label: String, val swatch: Long) {
    RED("red", "قرمز", 0xFFE53935),
    ORANGE("orange", "نارنجی", 0xFFFB8C00),
    YELLOW("yellow", "زرد", 0xFFFDD835),
    GREEN("green", "سبز", 0xFF43A047),
    CYAN("cyan", "فیروزه‌ای", 0xFF00ACC1),
    BLUE("blue", "آبی", 0xFF1E88E5),
    PURPLE("purple", "بنفش", 0xFF8E24AA),
    PINK("pink", "صورتی", 0xFFEC407A),
    BROWN("brown", "قهوه‌ای", 0xFF6D4C41),
    GRAY("gray", "خاکستری", 0xFF757575),
    BLACK("black", "سیاه", 0xFF212121),
    WHITE("white", "سفید", 0xFFFAFAFA),
    ;

    companion object {
        fun parse(text: String): ColorBucket? {
            val clean = SearchParser.normalize(text).trim()
            return entries.firstOrNull {
                it.key == clean || SearchParser.normalize(it.label) == clean
            }
        }

        fun byKey(key: String): ColorBucket? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Dominant-colour index for photos. Photos carry no colour metadata, so the thumbnail of each
 * image is fetched once (through the site's image CDN, 120px) and classified into a bucket.
 * Results are cached on disk, which makes repeat searches instant.
 */
object ColorIndex {

    private const val THUMB = "https://i0.wp.com/"
    private const val SAVE_EVERY = 40

    private val cache = HashMap<String, ColorBucket>()
    private val lock = Any()
    private var file: File? = null
    private var pending = 0

    fun init(context: Context) {
        file = File(context.filesDir, "color_index.json")
        load()
    }

    fun cached(key: String): ColorBucket? = synchronized(lock) { cache[key] }

    fun photoKey(id: Long): String = "p" + id

    fun videoKey(url: String): String = "v" + url

    fun size(): Int = synchronized(lock) { cache.size }

    private val gate = Semaphore(6)

    /** Classifies a whole page, at most six thumbnails in flight. Cached keys return at once. */
    suspend fun annotate(items: List<Pair<String, String>>) = coroutineScope {
        items.map { (key, url) ->
            async { gate.withPermit { analyze(key, url) } }
        }.awaitAll()
    }

    suspend fun analyze(key: String, imageUrl: String): ColorBucket? {
        cached(key)?.let { return it }
        if (imageUrl.isBlank()) return null
        val bytes = runCatching { Net.bytes(thumbUrl(imageUrl)) }.getOrNull()
            ?: runCatching { Net.bytes(imageUrl) }.getOrNull()
            ?: return null
        val bucket = runCatching { classifyBytes(bytes) }.getOrNull() ?: return null
        synchronized(lock) {
            cache[key] = bucket
            if (++pending >= SAVE_EVERY) saveLocked()
        }
        return bucket
    }

    fun clear() {
        synchronized(lock) {
            cache.clear()
            pending = 0
            file?.delete()
        }
    }

    fun thumbUrl(url: String): String {
        // HttpUrl keeps existing %XX escapes and percent-encodes the Persian file names.
        val http = url.toHttpUrlOrNull() ?: return url
        return "$THUMB${http.host}${http.encodedPath}?resize=120,120"
    }

    fun classifyBytes(bytes: ByteArray): ColorBucket? {
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val bucket = classify(bitmap)
        bitmap.recycle()
        return bucket
    }

    fun classify(bitmap: Bitmap): ColorBucket {
        val hueWeight = FloatArray(36)
        var achromatic = 0
        var achromaticValue = 0f
        var chromatic = 0
        var samples = 0
        val hsv = FloatArray(3)
        val stepX = (bitmap.width / 48).coerceAtLeast(1)
        val stepY = (bitmap.height / 48).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) < 40) {
                    x += stepX
                    continue
                }
                Color.colorToHSV(pixel, hsv)
                if (hsv[1] < 0.18f || hsv[2] < 0.15f) {
                    achromatic++
                    achromaticValue += hsv[2]
                } else {
                    chromatic++
                    val bin = (hsv[0] / 10f).toInt().coerceIn(0, 35)
                    hueWeight[bin] += hsv[1] * hsv[2]
                }
                samples++
                x += stepX
            }
            y += stepY
        }
        if (samples == 0) return ColorBucket.GRAY

        if (chromatic < 0.25f * samples) {
            val average = achromaticValue / achromatic.coerceAtLeast(1)
            return when {
                average < 0.18f -> ColorBucket.BLACK
                average > 0.80f -> ColorBucket.WHITE
                else -> ColorBucket.GRAY
            }
        }
        val best = hueWeight.indices.maxByOrNull { hueWeight[it] } ?: 0
        val share = (hueWeight[best] / hueWeight.sum()).coerceIn(0f, 1f)
        return classifyHue(best * 10f + 5f, share)
    }

    fun classifyHue(hue: Float, saturation: Float): ColorBucket = when {
        hue < 15f || hue >= 345f -> ColorBucket.RED
        hue < 40f -> if (saturation < 0.25f) ColorBucket.BROWN else ColorBucket.ORANGE
        hue < 68f -> ColorBucket.YELLOW
        hue < 165f -> ColorBucket.GREEN
        hue < 200f -> ColorBucket.CYAN
        hue < 262f -> ColorBucket.BLUE
        hue < 292f -> ColorBucket.PURPLE
        hue < 330f -> ColorBucket.PINK
        else -> ColorBucket.RED
    }

    private fun load() {
        val target = file ?: return
        if (!target.exists()) return
        runCatching {
            val root = Json.parseToJsonElement(target.readText()) as JsonObject
            root.forEach { (key, value) ->
                val bucket = ColorBucket.byKey(value.jsonPrimitive.content) ?: return@forEach
                cache[key] = bucket
            }
        }
    }

    private fun saveLocked() {
        val target = file ?: return
        pending = 0
        val text = cache.entries.joinToString(",", "{", "}") { (key, bucket) ->
            "\"" + key.replace("\"", "") + "\":\"" + bucket.key + "\""
        }
        runCatching { target.writeText(text) }
    }
}
