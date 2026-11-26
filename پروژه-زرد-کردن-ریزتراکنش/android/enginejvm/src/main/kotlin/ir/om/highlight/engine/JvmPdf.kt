package ir.om.highlight.engine

import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.graphics.image.PDImage
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.awt.geom.Point2D
import java.io.File

/** JVM backend used by the self-test; mirrors the Android backend one-to-one. */
class JvmPdf private constructor(private val doc: PDDocument) : PageReader, AutoCloseable {

    override val pageCount: Int get() = doc.numberOfPages

    override fun words(page: Int): List<Word> {
        val collector = Glyphs()
        collector.startPage = page
        collector.endPage = page
        collector.getText(doc)
        return Grouping.words(collector.glyphs)
    }

    override fun segments(page: Int): Pair<List<FloatArray>, List<FloatArray>> {
        val pdPage = doc.getPage(page - 1)
        val sink = LineSink(geometry(pdPage))
        Paths(pdPage, sink).run()
        return sink.horizontal to sink.vertical
    }

    override fun close() = doc.close()

    private class Glyphs : PDFTextStripper() {
        val glyphs = ArrayList<Glyph>()
        init { sortByPosition = false }

        override fun processTextPosition(text: TextPosition?) {
            if (text != null) {
                val s = text.unicode ?: ""
                if (s.isNotBlank()) {
                    glyphs.add(
                        Glyph(
                            s = s,
                            x = text.xDirAdj,
                            y = text.yDirAdj,
                            w = text.widthDirAdj,
                            h = maxOf(text.height, 1f),
                        )
                    )
                }
            }
            super.processTextPosition(text)
        }
    }

    private class Paths(page: PDPage, private val sink: LineSink) : PDFGraphicsStreamEngine(page) {
        private var cx = 0f
        private var cy = 0f

        override fun appendRectangle(p0: Point2D?, p1: Point2D?, p2: Point2D?, p3: Point2D?) {
            if (p0 != null && p2 != null) sink.rect(p0.x.toFloat(), p0.y.toFloat(), p2.x.toFloat(), p2.y.toFloat())
        }

        override fun drawImage(pdImage: PDImage?) = Unit
        override fun clip(windingRule: Int) = Unit
        override fun moveTo(x: Float, y: Float) { cx = x; cy = y }
        override fun lineTo(x: Float, y: Float) { sink.segment(cx, cy, x, y); cx = x; cy = y }
        override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { cx = x3; cy = y3 }
        override fun getCurrentPoint(): Point2D = Point2D.Float(cx, cy)
        override fun closePath() = Unit
        override fun endPath() = Unit
        override fun strokePath() = Unit
        override fun fillPath(windingRule: Int) = Unit
        override fun fillAndStrokePath(windingRule: Int) = Unit
        override fun shadingFill(shadingName: org.apache.pdfbox.cos.COSName?) = Unit

        fun run() { processPage(page) }
    }

    companion object {
        fun geometry(page: PDPage): PageGeometry {
            val crop = page.cropBox
            val rotation = ((page.rotation % 360) + 360) % 360
            return PageGeometry(crop.lowerLeftX, crop.lowerLeftY, crop.upperRightX, crop.upperRightY, rotation)
        }

        fun open(file: File): JvmPdf = JvmPdf(PDDocument.load(file))
    }
}
