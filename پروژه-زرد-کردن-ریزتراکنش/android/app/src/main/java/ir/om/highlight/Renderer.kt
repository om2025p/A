package ir.om.highlight

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import ir.om.highlight.engine.Box
import ir.om.highlight.engine.Row
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object Renderer {

    private val highlightPaint = Paint().apply {
        color = Color.parseColor("#FFF06A")
        style = Paint.Style.FILL
        alpha = 255
        xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
    }

    fun renderPage(renderer: PdfRenderer, index: Int, dpi: Int): Bitmap {
        renderer.openPage(index).use { page ->
            val w = maxOf((page.width * dpi / 72f).toInt(), 1)
            val h = maxOf((page.height * dpi / 72f).toInt(), 1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bmp
        }
    }

    fun paintHighlights(bmp: Bitmap, boxes: List<Box>, pageWidthPoints: Float) {
        if (boxes.isEmpty()) return
        val scale = bmp.width / pageWidthPoints
        val canvas = Canvas(bmp)
        val layer = canvas.saveLayer(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), null)
        for (b in boxes) {
            canvas.drawRect(b.x0 * scale, b.y0 * scale, b.x1 * scale, b.y1 * scale, highlightPaint)
        }
        canvas.restoreToCount(layer)
    }

    /** Renders the requested pages once, writing PNGs to a ZIP and (optionally) pages to one PDF. */
    fun export(
        pfd: ParcelFileDescriptor,
        pages: Int,
        rowsByPage: Map<Int, List<Box>>,
        pageWidths: Map<Int, Float>,
        dpi: Int,
        onlyMarked: Boolean,
        makePdf: Boolean,
        outDir: File,
        progress: (Int, Int) -> Unit,
    ): Pair<File?, File?> {
        outDir.mkdirs()
        outDir.listFiles()?.forEach { it.delete() }
        val zipFile = File(outDir, "highlighted_images.zip")
        val pdfFile = if (makePdf) File(outDir, "highlighted.pdf") else null

        val targets = if (onlyMarked) rowsByPage.keys.sorted() else (1..pages).toList()
        val pdf = if (makePdf) PDDocument() else null
        ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zip ->
            PdfRenderer(pfd).use { renderer ->
                var done = 0
                for (p in targets) {
                    val bmp = try {
                        renderPage(renderer, p - 1, dpi)
                    } catch (e: Exception) {
                        continue
                    }
                    paintHighlights(bmp, rowsByPage[p].orEmpty(), pageWidths[p] ?: bmp.width.toFloat())

                    val entry = ZipEntry("page_%03d.png".format(p))
                    zip.putNextEntry(entry)
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, zip)
                    zip.closeEntry()

                    if (pdf != null) {
                        val rect = PDRectangle(bmp.width * 72f / dpi, bmp.height * 72f / dpi)
                        val page = PDPage(rect)
                        pdf.addPage(page)
                        val image = LosslessFactory.createFromImage(pdf, bmp)
                        PDPageContentStream(pdf, page).use { cs ->
                            cs.drawImage(image, 0f, 0f, rect.width, rect.height)
                        }
                    }
                    bmp.recycle()
                    done++
                    progress(done, targets.size)
                }
            }
        }
        pdf?.use { it.save(pdfFile) }
        return zipFile to pdfFile
    }

    fun pageWidthPoints(pdfFile: File, pageIndex: Int): Float =
        PDDocument.load(pdfFile).use { doc -> widthOf(doc.getPage(pageIndex)) }

    fun pageWidths(pdfFile: File, pages: Collection<Int>): Map<Int, Float> =
        PDDocument.load(pdfFile).use { doc ->
            pages.associateWith { p -> widthOf(doc.getPage(p - 1)) }
        }

    private fun widthOf(page: PDPage): Float {
        val rotation = (page.rotation % 360 + 360) % 360
        return if (rotation == 90 || rotation == 270) page.cropBox.height else page.cropBox.width
    }
}
