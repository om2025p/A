package ir.om.highlight.engine

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.AlphaComposite
import java.awt.Color
import java.io.File
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    val file = File(args[0])
    val out = File(args[1])
    val wanted = args.getOrNull(2)?.toInt() ?: 1
    JvmPdf.open(file).use { reader ->
        val scan = Engine.scan(reader)
        val rows = scan.rows.filter { it.page == wanted }
        println("page $wanted rows=${rows.size} total=${scan.rows.size}")
        rows.take(2).forEach { println("   ${it.key} ${it.date} dep=${it.deposit} wd=${it.withdraw}") }
        PDDocument.load(file).use { doc ->
            val img = PDFRenderer(doc).renderImageWithDPI(wanted - 1, 130f)
            val g = img.createGraphics()
            g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f)
            g.color = Color(255, 240, 106)
            val scale = img.width.toFloat() / Display.widthPoints(
                PageGeometry(
                    doc.getPage(wanted - 1).cropBox.lowerLeftX,
                    doc.getPage(wanted - 1).cropBox.lowerLeftY,
                    doc.getPage(wanted - 1).cropBox.upperRightX,
                    doc.getPage(wanted - 1).cropBox.upperRightY,
                    ((doc.getPage(wanted - 1).rotation % 360) + 360) % 360,
                )
            )
            rows.take(3).forEach { r ->
                g.fillRect(
                    (r.box.x0 * scale).toInt(), (r.box.y0 * scale).toInt(),
                    ((r.box.x1 - r.box.x0) * scale).toInt(), ((r.box.y1 - r.box.y0) * scale).toInt(),
                )
            }
            g.dispose()
            ImageIO.write(img, "png", out)
            println("wrote ${out.absolutePath} ${img.width}x${img.height}")
        }
    }
}
