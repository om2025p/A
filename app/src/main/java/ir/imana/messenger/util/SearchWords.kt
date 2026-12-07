package ir.imana.messenger.util

import ir.imana.messenger.data.TextNormalizer

/**
 * جستجوی «کلمهٔ کامل».
 *
 * چرا این فایل وجود دارد: `LIKE '%کون%'` کلمه را وسط «میشکوندم» هم پیدا می‌کند.
 * اینجا بعد از نرمال‌سازی، هر مطابقت فقط وقتی معتبر است که از دو طرف با
 * کاراکتر غیرحرفی یا نیم‌فاصله احاطه شده باشد.
 *
 * نیم‌فاصله در نرمال‌سازی حذف می‌شود تا «می‌شود» و «میشود» یکسان جستجو شوند؛
 * برای همین محل آن جدا نگه داشته می‌شود و مرز کلمه حساب می‌شود.
 */
object SearchWords {

    class NormalizedText(
        val text: String,
        val origin: IntArray,
        /** softBreak[i] یعنی بین i-1 و i در متن اصلی نیم‌فاصله بوده است. */
        val softBreak: BooleanArray,
    )

    fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit()

    fun normalizeText(input: String): NormalizedText {
        val sb = StringBuilder(input.length)
        val origin = IntArray(input.length)
        val softBreak = BooleanArray(input.length + 1)
        var pendingBreak = false
        for (i in input.indices) {
            val ch = input[i]
            if (ch == '\u200C') {
                pendingBreak = true
                continue
            }
            val mapped = TextNormalizer.mapChar(ch) ?: continue
            val index = sb.length
            sb.append(mapped)
            origin[index] = i
            softBreak[index] = pendingBreak
            pendingBreak = false
        }
        return NormalizedText(sb.toString(), origin.copyOf(sb.length), softBreak)
    }

    fun normalizeQuery(query: String): String =
        TextNormalizer.normalize(query.trim()).replace(Regex("\\s+"), " ").trim()

    /** آیا عبارت، یک «کلمهٔ کامل» در متن است؟ */
    fun containsWord(text: String, query: String): Boolean {
        val q = normalizeQuery(query)
        if (q.isEmpty()) return false
        val normalized = normalizeText(text)
        return wordStarts(normalized.text, normalized.softBreak, q).isNotEmpty()
    }

    /** بازه‌های مطابقت در متن اصلی، برای هایلایت و برش اطراف. */
    fun wordRanges(text: String, query: String): List<IntRange> {
        val q = normalizeQuery(query)
        if (q.isEmpty()) return emptyList()
        val normalized = normalizeText(text)
        return wordStarts(normalized.text, normalized.softBreak, q).map { start ->
            val end = start + q.length - 1
            val rawStart = normalized.origin[start]
            val rawEnd = normalized.origin[end]
            if (rawStart <= rawEnd) rawStart..rawEnd else rawEnd..rawStart
        }
    }

    private fun wordStarts(text: String, softBreak: BooleanArray, query: String): List<Int> {
        if (query.isEmpty() || query.length > text.length) return emptyList()
        val out = ArrayList<Int>(2)
        var from = 0
        while (from <= text.length - query.length) {
            val index = text.indexOf(query, from)
            if (index < 0) break
            if (isWholeWord(text, softBreak, index, query)) out.add(index)
            from = index + 1
        }
        return out
    }

    private fun isWholeWord(
        text: String,
        softBreak: BooleanArray,
        index: Int,
        query: String,
    ): Boolean {
        val endPos = index + query.length
        val startOk = !isWordChar(query.first()) ||
            index == 0 ||
            !isWordChar(text[index - 1]) ||
            softBreak[index]
        val endOk = !isWordChar(query.last()) ||
            endPos >= text.length ||
            !isWordChar(text[endPos]) ||
            (endPos < softBreak.size && softBreak[endPos])
        return startOk && endOk
    }
}
