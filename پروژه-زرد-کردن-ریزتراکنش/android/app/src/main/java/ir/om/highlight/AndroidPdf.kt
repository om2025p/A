package ir.om.highlight

import android.graphics.Path
import android.graphics.PointF
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import ir.om.highlight.engine.Glyph
import ir.om.highlight.engine.Grouping
import ir.om.highlight.engine.LineSink
import ir.om.highlight.engine.PageGeometry
import ir.om.highlight.engine.PageReader
import ir.om.highlight.engine.Word
import java.io.Closeable
import java.io.File

/** Android backend (pdfbox-android). Mirrors the JVM backend used by the self-test. */
class AndroidPdf private constructor(private val doc: PDDocument) : PageReader, Closeable {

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

        init {
            sortByPosition = false
        }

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

        override fun appendRectangle(p0: PointF?, p1: PointF?, p2: PointF?, p3: PointF?) {
            if (p0 != null && p2 != null) sink.rect(p0.x, p0.y, p2.x, p2.y)
        }

        override fun drawImage(pdImage: PDImage?) = Unit
        override fun clip(fillType: Path.FillType?) = Unit
        override fun moveTo(x: Float, y: Float) { cx = x; cy = y }
        override fun lineTo(x: Float, y: Float) { sink.segment(cx, cy, x, y); cx = x; cy = y }
        override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { cx = x3; cy = y3 }
        override fun getCurrentPoint(): PointF = PointF(cx, cy)
        override fun closePath() = Unit
        override fun endPath() = Unit
        override fun strokePath() = Unit
        override fun fillPath(fillType: Path.FillType?) = Unit
        override fun fillAndStrokePath(fillType: Path.FillType?) = Unit
        override fun shadingFill(name: COSName?) = Unit

        fun run() { processPage(page) }
    }

    companion object {
        fun geometry(page: PDPage): PageGeometry {
            val crop = page.cropBox
            val rotation = ((page.rotation % 360) + 360) % 360
            return PageGeometry(crop.lowerLeftX, crop.lowerLeftY, crop.upperRightX, crop.upperRightY, rotation)
        }

        fun open(file: File): AndroidPdf = AndroidPdf(PDDocument.load(file))
    }
}
