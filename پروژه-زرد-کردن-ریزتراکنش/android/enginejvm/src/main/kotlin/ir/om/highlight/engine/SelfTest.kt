package ir.om.highlight.engine

import java.io.File

fun main(args: Array<String>) {
    val file = File(args.joinToString(" "))
    if (!file.exists()) { println("missing: $file"); return }
    val scan = JvmPdf.open(file).use { Engine.scan(it) }
    println("file      : ${file.name}")
    println("pages     : ${scan.pages}")
    println("rows      : ${scan.rows.size}")
    println("chain     : ${"%.3f".format(scan.chainRate)}")
    println("columns   : ${scan.columns}")
    println("fallback  : ${scan.fallbackPages}")
    scan.rows.take(3).forEach {
        println("  row ${it.key} ${it.date} ${it.time} dep=${it.deposit} wd=${it.withdraw} bal=${it.balance} card=${it.card}")
        println("      text: ${it.text.take(110)}")
    }
    for (needle in (System.getProperty("needles")?.split(",")?.filter { it.isNotBlank() } ?: listOf("6037701500764623", "IR590120020000008484667092", "انتقال", "شیماء زغیب"))) {
        val key = needle.replace(" ", "")
        val hits = scan.rows.count {
            it.text.replace(" ", "").contains(key) || it.textRtl.replace(" ", "").contains(key)
        }
        println("search '$needle' -> $hits rows")
    }
    val bad = scan.rows.filter { it.ok == false }
    println("chain mismatches: ${bad.size}")
    bad.take(2).forEach { println("   mismatch row ${it.key} dep=${it.deposit} wd=${it.withdraw} bal=${it.balance} ${it.text.take(90)}") }
}
