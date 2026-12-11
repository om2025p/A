package app.privatemedia.browser.core

import java.text.Normalizer

/**
 * Query syntax, all optional and combinable:
 *   word            must appear (all words are ANDed)
 *   "two words"     exact phrase
 *   -word           must not appear
 *   star:           only items in the star list
 *   saved:          only items in the watch later list
 *   hd:             only videos marked HD
 *   dur:>3m         longer than 3 minutes (s = seconds, m = minutes)
 *   dur:<90         shorter than 90 seconds
 *   quality:hd,fhd  videos of these qualities
 *   color:قرمز      photos whose dominant colour is that bucket
 */
data class SearchQuery(
    val terms: List<String> = emptyList(),
    val excluded: List<String> = emptyList(),
    val onlyStarred: Boolean = false,
    val onlySaved: Boolean = false,
    val hdOnly: Boolean = false,
    val minDurationSec: Int? = null,
    val maxDurationSec: Int? = null,
    val minLikes: Int? = null,
    val minViews: Int? = null,
    val qualities: Set<String> = emptySet(),
    val color: ColorBucket? = null,
) {
    val isEmpty: Boolean
        get() = terms.isEmpty() && excluded.isEmpty() && !onlyStarred && !onlySaved &&
            !hdOnly && minDurationSec == null && maxDurationSec == null &&
            minLikes == null && minViews == null && qualities.isEmpty() && color == null
}

object SearchParser {

    fun parse(raw: String): SearchQuery {
        val tokens = tokenize(raw)
        var starred = false
        var saved = false
        var hd = false
        var min: Int? = null
        var max: Int? = null
        var minLikes: Int? = null
        var minViews: Int? = null
        var color: ColorBucket? = null
        val qualities = mutableSetOf<String>()
        val terms = mutableListOf<String>()
        val excluded = mutableListOf<String>()

        tokens.forEach { token ->
            val lower = token.lowercase()
            when {
                lower == "star:" || lower == "★" -> starred = true
                lower == "saved:" || lower == "🔖" -> saved = true
                lower == "hd:" -> hd = true
                lower.startsWith("quality:") || lower.startsWith("q:") -> {
                    lower.substringAfter(':').split(',').forEach { q ->
                        val clean = normalize(q)
                        if (clean.isNotBlank()) qualities += clean
                    }
                }
                lower.startsWith("color:") || lower.startsWith("رنگ:") -> {
                    ColorBucket.parse(lower.substringAfter(':'))?.let { color = it }
                }
                lower.startsWith("likes:") || lower.startsWith("views:") -> {
                    val value = count(lower.substringAfter(':'))
                    if (lower.startsWith("likes:")) minLikes = value else minViews = value
                }
                lower.startsWith("dur:") -> {
                    val range = durationRange(lower.removePrefix("dur:"))
                    if (range != null) {
                        min = range.first ?: min
                        max = range.second ?: max
                    } else {
                        terms += normalize(token)
                    }
                }
                token.startsWith("-") && token.length > 1 -> excluded += normalize(token.substring(1))
                else -> normalize(token).takeIf { it.isNotBlank() }?.let { terms += it }
            }
        }
        return SearchQuery(
            terms = terms,
            excluded = excluded,
            onlyStarred = starred,
            onlySaved = saved,
            hdOnly = hd,
            minDurationSec = min,
            maxDurationSec = max,
            minLikes = minLikes,
            minViews = minViews,
            qualities = qualities,
            color = color,
        )
    }

    /** Folds Arabic/Persian letter variants, digits, ZWNJ and diacritics so search is forgiving. */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD)
        val stripped = buildString {
            decomposed.forEach { ch ->
                when {
                    Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> Unit
                    ch == '\u064A' || ch == '\u0649' -> append('ی')
                    ch == '\u0643' -> append('ک')
                    ch == '\u200C' || ch == '\u200D' || ch == '\u0640' -> append(' ')
                    ch in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                    ch in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                    else -> append(ch.lowercaseChar())
                }
            }
        }
        return stripped.replace(Regex("\\s+"), " ").trim()
    }

    private fun tokenize(raw: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var negative = false
        var atBoundary = true
        raw.forEach { ch ->
            when {
                ch == '"' -> {
                    quoted = !quoted
                    atBoundary = false
                }
                ch.isWhitespace() && !quoted -> {
                    if (current.isNotEmpty()) {
                        out += (if (negative) "-" else "") + current.toString()
                        current.clear()
                        negative = false
                    }
                    atBoundary = true
                }
                ch == '-' && !quoted && current.isEmpty() && atBoundary -> {
                    negative = true
                    atBoundary = false
                }
                else -> {
                    current.append(ch)
                    atBoundary = false
                }
            }
        }
        if (current.isNotEmpty()) out += (if (negative) "-" else "") + current.toString()
        return out
    }

    /** ">100", "100", "1.2K" and "۳٫۵ هزار" style counters to a plain number. */
    fun count(spec: String): Int? {
        val text = normalize(spec).removePrefix(">").removePrefix("=").trim()
        if (text.isEmpty()) return null
        val multiplier = when {
            text.endsWith("k") -> 1_000
            text.endsWith("m") -> 1_000_000
            text.contains("هزار") -> 1_000
            else -> 1
        }
        val number = text
            .removeSuffix("k")
            .removeSuffix("m")
            .replace("هزار", "")
            .replace("٫", ".")
            .replace(",", "")
            .trim()
        val value = number.toDoubleOrNull() ?: return null
        return (value * multiplier).toInt()
    }

    private fun durationRange(spec: String): Pair<Int?, Int?>? {
        if (spec.isEmpty()) return null
        val op = spec.first()
        val value = seconds(spec.drop(1)) ?: return null
        return when (op) {
            '>' -> value to null
            '<' -> null to value
            '=' -> value to value
            else -> null
        }
    }

    private fun seconds(text: String): Int? {
        val unit = text.lastOrNull() ?: return null
        return when {
            unit == 's' || unit == 'ث' -> text.dropLast(1).toIntOrNull()
            unit == 'm' || unit == 'د' -> text.dropLast(1).toIntOrNull()?.times(60)
            else -> text.toIntOrNull()
        }
    }
}

object SearchMatch {

    fun matches(
        query: SearchQuery,
        haystack: String,
        starred: Boolean = false,
        saved: Boolean = false,
        hd: Boolean = false,
        durationSec: Int? = null,
        likes: Int? = null,
        views: Int? = null,
        quality: String = "",
    ): Boolean {
        if (query.isEmpty) return true
        if (query.onlyStarred && !starred) return false
        if (query.onlySaved && !saved) return false
        if (query.hdOnly && !hd) return false
        query.minDurationSec?.let { min -> if (durationSec == null || durationSec < min) return false }
        query.maxDurationSec?.let { max -> if (durationSec == null || durationSec > max) return false }
        query.minLikes?.let { min -> if (likes == null || likes < min) return false }
        query.minViews?.let { min -> if (views == null || views < min) return false }
        if (query.qualities.isNotEmpty()) {
            val label = SearchParser.normalize(quality)
            if (query.qualities.none { label.contains(it) }) return false
        }

        val text = SearchParser.normalize(haystack)
        if (query.terms.any { !text.contains(it) }) return false
        if (query.excluded.any { text.contains(it) }) return false
        return true
    }

    /**
     * Turns a file URL into searchable words: percent-decoding exposes Persian file names,
     * and separators become spaces so "عکس-سکسی" matches the query "عکس سکسی".
     */
    fun humanize(url: String): String {
        val decoded = runCatching { java.net.URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)
        return decoded
            .replace('%', ' ')
            .replace('/', ' ')
            .replace('-', ' ')
            .replace('_', ' ')
            .replace('+', ' ')
    }

    /** Relevance: term hits weigh more when the phrase appears as a whole. */
    fun score(haystack: String, query: SearchQuery): Int {
        if (query.isEmpty) return 0
        val text = SearchParser.normalize(haystack)
        var score = 0
        query.terms.forEach { term ->
            var index = text.indexOf(term)
            var count = 0
            while (index >= 0 && count < 5) {
                count++
                index = text.indexOf(term, index + term.length)
            }
            score += count * 10
        }
        val phrase = query.terms.joinToString(" ")
        if (phrase.isNotEmpty() && text.contains(phrase)) score += 25
        return score
    }

    /** "12:34" or "1:02:03" to seconds; null when the label is not a duration. */
    fun durationSeconds(label: String): Int? {
        val parts = SearchParser.normalize(label).split(':')
        if (parts.size !in 2..3) return null
        val numbers = parts.map { it.trim().toIntOrNull() ?: return null }
        return when (numbers.size) {
            2 -> numbers[0] * 60 + numbers[1]
            else -> numbers[0] * 3600 + numbers[1] * 60 + numbers[2]
        }
    }
}
