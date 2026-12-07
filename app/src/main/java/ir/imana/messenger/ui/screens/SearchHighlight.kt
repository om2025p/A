package ir.imana.messenger.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import ir.imana.messenger.util.SearchWords

/**
 * بازه‌های مطابقت با عبارت جستجو؛ فقط «کلمهٔ کامل» تا هایلایت با نتیجه فهرست یکی باشد.
 */
fun matchRanges(text: String, query: String): List<IntRange> =
    SearchWords.wordRanges(text, query)

/** برش کوتاهی از متن اطراف اولین مطابقت. */
fun snippetAround(text: String, query: String, radius: Int = 45): String {
    val ranges = matchRanges(text, query)
    if (ranges.isEmpty()) return text.take(radius * 2)
    val first = ranges.first()
    val start = (first.first - radius).coerceAtLeast(0)
    val end = (first.last + radius).coerceAtMost(text.length - 1)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < text.length - 1) "…" else ""
    return prefix + text.substring(start, end + 1).replace('\n', ' ') + suffix
}

fun highlight(
    text: String,
    query: String,
    color: Color,
    textColor: Color? = null,
): AnnotatedString = buildAnnotatedString {
    val ranges = matchRanges(text, query)
    if (ranges.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    var cursor = 0
    ranges.forEach { range ->
        if (range.first > cursor) append(text.substring(cursor, range.first))
        pushStyle(
            SpanStyle(
                background = color,
                color = textColor ?: Color.Unspecified,
                fontWeight = FontWeight.Bold,
            )
        )
        append(text.substring(range.first, range.last + 1))
        pop()
        cursor = range.last + 1
    }
    if (cursor < text.length) append(text.substring(cursor))
}
