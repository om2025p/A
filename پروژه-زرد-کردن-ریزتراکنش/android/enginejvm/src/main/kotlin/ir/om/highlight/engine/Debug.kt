package ir.om.highlight.engine

import java.io.File

fun main(args: Array<String>) {
    val file = File(args.joinToString(" "))
    JvmPdf.open(file).use { reader ->
        for (p in 1..minOf(2, reader.pageCount)) {
            val words = reader.words(p)
            println("== page $p words=${words.size}")
            words.take(12).forEach { println("   ${it.s} | x=${it.x0.toInt()}..${it.x1.toInt()} y=${it.y0.toInt()}..${it.y1.toInt()}") }
            val (h, v) = reader.segments(p)
            val sep = Layout.separators(words, h, v)
            val bands = Layout.bands(sep.first, words)
            println("hLines=${h.size} vLines=${v.size} bands=${bands.size}")
            println("ys=${sep.first.take(12).map { it.toInt() }}")
            println("xs=${sep.second.take(24).map { it.toInt() }}")
            println("header=${Layout.header(words, bands, sep.second)}")
            val rows = Engine.scan(object : PageReader {
                override val pageCount = 1
                override fun words(page: Int) = words
                override fun segments(page: Int) = h to v
            })
            println("single-page rows=${rows.rows.size}")
        }
    }
}
