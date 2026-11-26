package ir.om.highlight.engine

import java.io.File
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A rectangle in display space: origin top-left, y grows downwards, unit = PDF point. */
data class Box(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    val w: Float get() = x1 - x0
    val h: Float get() = y1 - y0
}

data class Row(
    val key: String,
    val page: Int,
    val date: String,
    val time: String?,
    val rowNo: Long?,
    val deposit: Long,
    val withdraw: Long,
    val balance: Long?,
    val card: String?,
    val desc: String?,
    val text: String,
    val textRtl: String,
    val box: Box,
    var ok: Boolean? = null,
)

data class Scan(
    val pages: Int,
    val rows: List<Row>,
    val chainRate: Double,
    val columns: Map<String, Int>,
    val fallbackPages: List<Int>,
)

class Glyph(
    val s: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    val right: Float get() = x + w
    val cy: Float get() = y - h * 0.45f
}

class Word(val s: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    val cx: Float get() = (x0 + x1) / 2
    val cy: Float get() = (y0 + y1) / 2
}

object Text {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun norm(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        var s = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch in '\u06F0'..'\u06F9' -> sb.append('0' + (ch - '\u06F0'))
                ch in '\u0660'..'\u0669' -> sb.append('0' + (ch - '\u0660'))
                ch == '\u064A' || ch == '\u0649' -> sb.append('ی')
                ch == '\u0643' -> sb.append('ک')
                ch == '\u200C' || ch == '\u200D' || ch == '\u200E' || ch == '\u200F' || ch == '\u061C' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        s = sb.toString()
        // Arabic presentation forms left over by fonts without ToUnicode are folded by NFKC already;
        // collapse whitespace as a last step so patterns see single spaces.
        return s.replace(Regex("\\s+"), " ").trim()
    }

    fun digits(s: String): String = s.filter { it.isDigit() }

    private val amountRe = Regex("""\d{1,3}(?:,\d{3})+|\d{3,}""")

    fun toAmount(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val t = norm(raw).replace("٫", ",")
        val m = amountRe.find(t) ?: return null
        return m.value.replace(",", "").toLongOrNull()
    }

    fun amounts(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return amountRe.findAll(norm(raw)).mapNotNull { it.value.replace(",", "").toLongOrNull() }.toList()
    }

    val dateRe = Regex("""(1[3-4]\d{2})/(\d{2})/(\d{2})""")
    val timeRe = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?""")
}

private fun mergeValues(values: List<Float>, tolerance: Float = 2.5f): List<Float> {
    val sorted = values.sorted()
    val out = ArrayList<Float>()
    for (v in sorted) {
        if (out.isEmpty() || abs(v - out.last()) > tolerance) out.add(v)
    }
    return out
}

private fun groupWords(glyphs: List<Glyph>): List<Word> {
    if (glyphs.isEmpty()) return emptyList()
    val lines = ArrayList<MutableList<Glyph>>()
    val lineCenters = ArrayList<Float>()
    for (g in glyphs.sortedBy { it.cy }) {
        var target = -1
        for (i in lineCenters.indices) {
            if (abs(lineCenters[i] - g.cy) <= maxOf(g.h, 2f) * 0.55f) { target = i; break }
        }
        if (target < 0) { lines.add(arrayListOf(g)); lineCenters.add(g.cy) }
        else lines[target].add(g)
    }
    val words = ArrayList<Word>()
    for (line in lines) {
        val sorted = line.sortedBy { it.x }
        var group = arrayListOf(sorted.first())
        for (g in sorted.drop(1)) {
            val prev = group.last()
            val gap = g.x - prev.right
            if (gap <= maxOf(0.9f, prev.h * 0.34f)) {
                group.add(g)
            } else {
                words.add(buildWord(group))
                group = arrayListOf(g)
            }
        }
        words.add(buildWord(group))
    }
    return words
}

// Presentation forms (U+FB50-FDFF, U+FE70-FEFF) must count as Arabic too: many Persian
// PDFs emit them directly and NFKC folds them to base letters later.
private val arabicRe = Regex("[\u0600-\u06FF\u0750-\u077F\uFB50-\uFDFF\uFE70-\uFEFF]")


private fun isArabic(g: Glyph) = arabicRe.matches(g.s)

private fun buildWord(glyphs: MutableList<Glyph>): Word {
    // Persian runs are painted left-to-right in these statements, so their logical text is
    // the reversed visual sequence; Latin/digit runs are already in reading order.
    val runs = ArrayList<MutableList<Glyph>>()
    for (g in glyphs) {
        if (runs.isEmpty() || isArabic(runs.last().last()) != isArabic(g)) runs.add(arrayListOf(g))
        else runs.last().add(g)
    }
    val text = runs.joinToString(" ") { run ->
        if (!isArabic(run.first())) run.joinToString("") { it.s }
        else {
            // Some producers paint Persian runs right-to-left (logical order), others
            // left-to-right (visual order). Decide from the actual x progression.
            val ascending = run.zipWithNext().count { (a, b) -> b.x > a.x } * 2 > run.size
            val ordered = if (ascending) run.sortedByDescending { it.x } else run.sortedBy { it.x }
            ordered.joinToString("") { it.s }
        }
    }
    val h = glyphs.maxOf { it.h }
    return Word(
        s = Text.norm(text),
        x0 = glyphs.minOf { it.x },
        y0 = glyphs.minOf { it.y } - h * 0.75f,
        x1 = glyphs.maxOf { it.right },
        y1 = glyphs.maxOf { it.y } + h * 0.25f,
    )
}

private fun wordOf(text: String, a: Glyph, b: Glyph): Word {
    val h = max(a.h, b.h)
    return Word(
        s = Text.norm(text),
        x0 = min(a.x, b.x),
        y0 = min(a.y, b.y) - h * 0.75f,
        x1 = max(a.right, b.right),
        y1 = max(a.y, b.y) + h * 0.25f,
    )
}

private fun tableSeparators(
    words: List<Word>,
    hLines: List<FloatArray>,
    vLines: List<FloatArray>,
): Triple<List<Float>, List<Float>, Boolean> {
    // Row separators span the whole table width; column separators are often drawn per
    // cell in rotated reports, so they only need to sit inside the table's x range.
    val rowLines = hLines.filter { it[1] - it[0] >= 60f }
    val ys = mergeValues(rowLines.map { it[2] }, 2.0f)
    if (ys.size >= 3) {
        val left = rowLines.minOf { it[0] } - 3f
        val right = rowLines.maxOf { it[1] } + 3f
        val columns = mergeValues(
            vLines.filter { it[2] in left..right && (it[1] - it[0]) >= 8f }.map { it[2] },
            3.0f,
        )
        if (columns.size >= 3) return Triple(ys, columns, true)
    }
    val fallbackY = mergeValues(words.map { it.cy }, 4f)
    val fallbackX = mergeValues(words.map { it.x0 }, 3f)
    return Triple(fallbackY, fallbackX, false)
}

/** Builds the row bands (pairs of consecutive y separators) that hold text. */
private fun rowBands(ys: List<Float>, words: List<Word>): List<Pair<Float, Float>> {
    val bands = ArrayList<Pair<Float, Float>>()
    for (i in 0 until ys.size - 1) {
        val a = ys[i]
        val b = ys[i + 1]
        if (b - a < 8f) continue
        if (words.any { it.cy >= a && it.cy <= b }) bands.add(a to b)
    }
    if (bands.isNotEmpty()) return bands
    val centers = mergeValues(words.map { it.cy }, 4f)
    return centers.map { y -> (y - 6f) to (y + 6f) }
}

private fun headerColumns(
    words: List<Word>,
    bands: List<Pair<Float, Float>>,
    xs: List<Float>,
): Map<String, Int>? {
    val labels = mapOf(
        "date" to listOf("تاریخ"),
        "time" to listOf("زمان", "ساعت"),
        "row" to listOf("ردیف"),
        "deposit" to listOf("واریز", "بستانکار"),
        "withdraw" to listOf("برداشت", "بدهکار"),
        "balance" to listOf("مانده", "موجودی"),
        "card" to listOf("کارت"),
        "desc" to listOf("توضیحات", "شرح"),
    )
    for ((a, b) in bands) {
        val inBand = words.filter { it.cy >= a && it.cy <= b }
        val joined = inBand.joinToString(" ") { it.s }
        if (!joined.contains("تاریخ")) continue
        if (!(joined.contains("واریز") || joined.contains("برداشت") || joined.contains("مانده"))) continue
        val map = LinkedHashMap<String, Int>()
        for (w in inBand) {
            for ((key, needles) in labels) {
                if (map.containsKey(key)) continue
                if (needles.any { w.s.contains(it) }) {
                    val idx = xs.indexOfLast { it <= w.cx }.coerceAtLeast(0)
                    map[key] = idx.coerceAtMost(maxOf(xs.size - 2, 0))
                }
            }
        }
        if (map.containsKey("date") && (map.containsKey("deposit") || map.containsKey("withdraw"))) {
            if (map["deposit"] == map["withdraw"] && map.containsKey("withdraw")) {
                val d = map["withdraw"]!!
                map["deposit"] = if (d > 0) d - 1 else d + 1
            }
            return map
        }
    }
    return null
}

private fun cellIndex(xs: List<Float>, x: Float): Int {
    if (xs.isEmpty()) return 0
    val i = xs.indexOfLast { it <= x }
    return if (i < 0) 0 else i
}

/** Turns platform glyph tuples into words (splitting on whitespace-sized gaps). */
object Grouping {
    fun words(glyphs: List<Glyph>): List<Word> = groupWords(glyphs)
}

/** Table geometry shared by both PDF backends. */
object Layout {
    fun separators(words: List<Word>, h: List<FloatArray>, v: List<FloatArray>) =
        tableSeparators(words, h, v)

    fun bands(ys: List<Float>, words: List<Word>) = rowBands(ys, words)

    fun header(words: List<Word>, bands: List<Pair<Float, Float>>, xs: List<Float>) =
        headerColumns(words, bands, xs)
}

/**
 * Platform bridge: the Android app implements it with pdfbox-android, the JVM self-test with
 * Apache PDFBox. Coordinates must be display space (origin top-left, y down, PDF points).
 */
interface PageReader {
    val pageCount: Int
    fun words(page: Int): List<Word>
    fun segments(page: Int): Pair<List<FloatArray>, List<FloatArray>>
}

object Engine {

    fun scan(reader: PageReader, progress: ((Int, Int) -> Unit)? = null): Scan {
        val pages = reader.pageCount
        val rows = ArrayList<Row>()
        var columns: Map<String, Int>? = null
        val fallbackPages = ArrayList<Int>()

        for (p in 1..pages) {
            val words = try {
                reader.words(p)
            } catch (e: Exception) {
                emptyList()
            }
            if (words.isEmpty()) {
                fallbackPages.add(p)
                progress?.invoke(p, pages)
                continue
            }
            val (hSeg, vSeg) = try {
                reader.segments(p)
            } catch (e: Exception) {
                emptyList<FloatArray>() to emptyList<FloatArray>()
            }
            val (ys, xs, _) = tableSeparators(words, hSeg, vSeg)
            val bands = rowBands(ys, words)
            if (columns == null) columns = headerColumns(words, bands, xs)
            if (columns != null) rows.addAll(parseRows(p, bands, xs, words, columns!!))
            progress?.invoke(p, pages)
        }

        val (ordered, rate) = validate(rows)
        return Scan(pages, ordered, rate, columns ?: emptyMap(), fallbackPages)
    }

    private fun parseRows(
        pageNumber: Int,
        bands: List<Pair<Float, Float>>,
        xs: List<Float>,
        words: List<Word>,
        columns: Map<String, Int>,
    ): List<Row> {
        val out = ArrayList<Row>()
        val left = xs.firstOrNull() ?: 0f
        val right = xs.lastOrNull() ?: 0f
        for ((a, b) in bands) {
            val inBand = words.filter { it.cy >= a && it.cy <= b }
            if (inBand.isEmpty()) continue
            val cells = HashMap<Int, MutableList<String>>()
            for (w in inBand) {
                cells.getOrPut(cellIndex(xs, w.cx)) { ArrayList() }.add(w.s)
            }
            fun cell(name: String): List<String> = cells[columns[name] ?: -1] ?: emptyList()

            val date = cell("date").firstOrNull { Text.dateRe.containsMatchIn(it) }
                ?: inBand.firstOrNull { Text.dateRe.containsMatchIn(it.s) }?.s
                ?: continue
            val rowText = inBand.joinToString(" ") { it.s }
            val card = Regex("""\d{16}""").findAll(rowText.replace(" ", ""))
                .map { it.value }.firstOrNull { it.startsWith("6") }
            val time = cell("time").firstOrNull { Text.timeRe.matches(it.trim()) }
                ?: Regex("""\b\d{1,2}:\d{2}(?::\d{2})?\b""").find(rowText)?.value
            val deposit = Text.amounts(cell("deposit").joinToString(" ")).lastOrNull() ?: 0L
            val withdraw = Text.amounts(cell("withdraw").joinToString(" ")).lastOrNull() ?: 0L
            val balance = Text.amounts(cell("balance").joinToString(" ")).firstOrNull()
            out.add(
                Row(
                    key = "$pageNumber:${(a * 10).toInt()}",
                    page = pageNumber,
                    date = Text.dateRe.find(date)!!.value,
                    time = time,
                    rowNo = Text.toAmount(cell("row").firstOrNull()),
                    deposit = deposit,
                    withdraw = withdraw,
                    balance = balance,
                    card = card,
                    desc = cell("desc").joinToString(" ").take(120).ifBlank { null },
                    text = rowText.take(400),
                    textRtl = inBand.sortedByDescending { it.cx }.joinToString(" ") { it.s }.take(400),
                    box = Box(left, a, right, b),
                )
            )
        }
        return out
    }

    private fun chainChain(rows: List<Row>): List<Row> {
        var previous: Long? = null
        for (r in rows) {
            r.ok = null
            val bal = r.balance
            if (previous != null && bal != null) {
                r.ok = abs(previous + r.deposit - r.withdraw - bal) <= 1
            }
            if (bal != null) previous = bal
        }
        return rows
    }

    private fun rate(rows: List<Row>): Double {
        val checked = rows.filter { it.ok != null }
        if (checked.isEmpty()) return 0.0
        return checked.count { it.ok == true }.toDouble() / checked.size
    }

    private fun validate(rows: List<Row>): Pair<List<Row>, Double> {
        val forward = rate(chainChain(rows.toMutableList()))
        val backward = rate(chainChain(rows.reversed().toMutableList()))
        val chosen = if (forward >= backward) chainChain(rows.toMutableList())
        else chainChain(rows.reversed().toMutableList())
        return chosen to maxOf(forward, backward)
    }
}

/** Page geometry needed to map PDF user space onto display space (origin top-left, y down). */
data class PageGeometry(
    val llx: Float,
    val lly: Float,
    val urx: Float,
    val ury: Float,
    val rotation: Int,
)

object Display {
    fun point(g: PageGeometry, x: Float, y: Float): FloatArray = when (g.rotation) {
        90 -> floatArrayOf(y - g.lly, x - g.llx)
        180 -> floatArrayOf(g.urx - x, y - g.lly)
        270 -> floatArrayOf(g.ury - y, g.urx - x)
        else -> floatArrayOf(x - g.llx, g.ury - y)
    }

    fun widthPoints(g: PageGeometry): Float =
        if (g.rotation == 90 || g.rotation == 270) g.ury - g.lly else g.urx - g.llx
}

/** Accumulates stroked/filled geometry as horizontal and vertical separators. */
class LineSink(private val geometry: PageGeometry) {
    val horizontal = ArrayList<FloatArray>()
    val vertical = ArrayList<FloatArray>()

    fun segment(xa: Float, ya: Float, xb: Float, yb: Float) {
        val a = Display.point(geometry, xa, ya)
        val b = Display.point(geometry, xb, yb)
        add(a[0], a[1], b[0], b[1])
    }

    fun rect(xa: Float, ya: Float, xb: Float, yb: Float) {
        val p = Display.point(geometry, xa, ya)
        val q = Display.point(geometry, xb, yb)
        val x0 = minOf(p[0], q[0]); val x1 = maxOf(p[0], q[0])
        val y0 = minOf(p[1], q[1]); val y1 = maxOf(p[1], q[1])
        if (y1 - y0 <= 2.0f && x1 - x0 >= 6f) horizontal.add(floatArrayOf(x0, x1, (y0 + y1) / 2))
        else if (x1 - x0 <= 2.0f && y1 - y0 >= 6f) vertical.add(floatArrayOf(y0, y1, (x0 + x1) / 2))
    }

    private fun add(ax: Float, ay: Float, bx: Float, by: Float) {
        val dx = kotlin.math.abs(ax - bx)
        val dy = kotlin.math.abs(ay - by)
        if (dy <= 1.2f && dx >= 6f) horizontal.add(floatArrayOf(minOf(ax, bx), maxOf(ax, bx), ay))
        else if (dx <= 1.2f && dy >= 6f) vertical.add(floatArrayOf(minOf(ay, by), maxOf(ay, by), ax))
    }
}
