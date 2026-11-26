package ir.om.highlight

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import ir.om.highlight.engine.Box
import ir.om.highlight.engine.Engine
import ir.om.highlight.engine.Row
import ir.om.highlight.engine.Scan
import ir.om.highlight.engine.Text
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private var scan: Scan? = null
    private var source: File? = null
    private val selected = LinkedHashSet<String>()
    private var tab = 0
    private var zipOut: File? = null
    private var pdfOut: File? = null

    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var info: TextView
    private lateinit var search: EditText
    private lateinit var filters: View
    private lateinit var card4: EditText
    private lateinit var amtMin: EditText
    private lateinit var amtMax: EditText
    private lateinit var count: TextView
    private lateinit var list: RecyclerView
    private lateinit var status: TextView
    private lateinit var scanBar: ProgressBar
    private lateinit var exportBar: ProgressBar
    private lateinit var dpi: Spinner
    private lateinit var onlyMarked: CheckBox
    private lateinit var shareZip: Button
    private lateinit var sharePdf: Button

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) load(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        setContentView(R.layout.activity_main)

        info = findViewById(R.id.info)
        search = findViewById(R.id.search)
        filters = findViewById(R.id.filters)
        card4 = findViewById(R.id.card4)
        amtMin = findViewById(R.id.amtMin)
        amtMax = findViewById(R.id.amtMax)
        count = findViewById(R.id.count)
        list = findViewById(R.id.list)
        status = findViewById(R.id.status)
        scanBar = findViewById(R.id.scanBar)
        exportBar = findViewById(R.id.exportBar)
        dpi = findViewById(R.id.dpi)
        onlyMarked = findViewById(R.id.onlyMarked)
        shareZip = findViewById(R.id.shareZip)
        sharePdf = findViewById(R.id.sharePdf)

        dpi.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("۲۰۰", "۳۰۰", "۴۰۰"))
        dpi.setSelection(1)
        list.layoutManager = LinearLayoutManager(this)

        findViewById<Button>(R.id.pick).setOnClickListener {
            picker.launch(arrayOf("application/pdf"))
        }
        findViewById<Button>(R.id.tabDates).setOnClickListener { tab = 0; refresh() }
        findViewById<Button>(R.id.tabTx).setOnClickListener { tab = 1; refresh() }
        findViewById<Button>(R.id.selectAll).setOnClickListener { selectAllVisible() }
        findViewById<Button>(R.id.clearSel).setOnClickListener {
            selected.clear(); refresh()
        }
        findViewById<Button>(R.id.export).setOnClickListener { startExport() }
        shareZip.setOnClickListener { share(zipOut) }
        sharePdf.setOnClickListener { share(pdfOut) }

        val watcher = object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = refresh()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        }
        search.addTextChangedListener(watcher)
        card4.addTextChangedListener(watcher)
        amtMin.addTextChangedListener(watcher)
        amtMax.addTextChangedListener(watcher)
    }

    private fun load(uri: Uri) {
        status.text = ""
        zipOut = null; pdfOut = null
        shareZip.visibility = View.GONE
        sharePdf.visibility = View.GONE
        io.execute {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            val target = File(cacheDir, "source.pdf")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            }
            ui.post {
                source = target
                selected.clear()
                scan = null
                info.text = "در حال خواندن…"
                scanBar.visibility = View.VISIBLE
                scanBar.progress = 0
            }
            try {
                val result = AndroidPdf.open(target).use { reader ->
                    Engine.scan(reader) { done, total ->
                        ui.post { scanBar.progress = (done * 100 / maxOf(total, 1)) }
                    }
                }
                ui.post {
                    scan = result
                    scanBar.visibility = View.GONE
                    info.text = "${result.pages} صفحه · ${result.rows.size} تراکنش · زنجیره ${"%.1f".format(result.chainRate * 100)}٪"
                    refresh()
                }
            } catch (e: Exception) {
                ui.post {
                    scanBar.visibility = View.GONE
                    info.text = "خواندن ناموفق"
                    status.text = e.message ?: "خطا"
                }
            }
        }
    }

    private fun queryTokens(): List<String> =
        Text.norm(search.text.toString()).replace(",", " ").split(" ")
            .map { it.trim() }.filter { it.isNotEmpty() }

    private fun visibleRows(): List<Row> {
        val rows = scan?.rows ?: return emptyList()
        val tokens = queryTokens()
        val c4 = card4.text.toString().filter { it.isDigit() }
        val lo = amtMin.text.toString().toLongOrNull()
        val hi = amtMax.text.toString().toLongOrNull()
        return rows.filter { r ->
            if (tokens.isNotEmpty()) {
                val hay = (r.text + " " + r.textRtl + " " + (r.card ?: "") + " " + r.date)
                    .replace(",", "").replace(" ", "")
                if (tokens.any { !hay.contains(it) }) return@filter false
            }
            if (c4.isNotEmpty() && !(r.card?.endsWith(c4) == true || r.text.contains(c4))) return@filter false
            if (lo != null && maxOf(r.deposit, r.withdraw) < lo) return@filter false
            if (hi != null && maxOf(r.deposit, r.withdraw) > hi) return@filter false
            true
        }
    }

    private fun visibleDates(): List<Pair<String, List<Row>>> =
        visibleRows().groupBy { it.date }.toList().sortedByDescending { it.first }

    private fun selectAllVisible() {
        val rows = if (tab == 0) visibleDates().flatMap { it.second } else visibleRows()
        rows.forEach { selected.add(it.key) }
        refresh()
    }

    private fun refresh() {
        val data = scan ?: return
        filters.visibility = if (tab == 1) View.VISIBLE else View.GONE
        search.hint =
            if (tab == 0) "جست‌وجوی تاریخ مثل 1402/02/08"
            else "جست‌وجو: شماره کارت، شبا، نام یا مبلغ"
        val rowsSelected = data.rows.count { it.key in selected }
        val daysSelected = data.rows.filter { it.key in selected }.map { it.date }.distinct().size
        count.text = "انتخاب‌شده: $rowsSelected سطر · $daysSelected روز"

        if (tab == 0) {
            val items = visibleDates()
            list.adapter = DateAdapter(items)
        } else {
            list.adapter = TxAdapter(visibleRows())
        }
    }

    private inner class DateAdapter(private val items: List<Pair<String, List<Row>>>) :
        RecyclerView.Adapter<DateAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val check: CheckBox = v.findViewById(R.id.check)
            val date: TextView = v.findViewById(R.id.date)
            val count: TextView = v.findViewById(R.id.count)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.row_date, parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, position: Int) {
            val (date, rows) = items[position]
            val all = rows.all { it.key in selected }
            h.date.text = date
            h.count.text = "${rows.size} سطر"
            h.check.setOnCheckedChangeListener(null)
            h.check.isChecked = all
            h.check.setOnCheckedChangeListener { _, checked ->
                if (checked) rows.forEach { selected.add(it.key) }
                else rows.forEach { selected.remove(it.key) }
                refresh()
            }
            h.itemView.setOnClickListener { h.check.isChecked = !h.check.isChecked }
        }
    }

    private inner class TxAdapter(private val items: List<Row>) : RecyclerView.Adapter<TxAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val check: CheckBox = v.findViewById(R.id.check)
            val head: TextView = v.findViewById(R.id.head)
            val money: TextView = v.findViewById(R.id.money)
            val desc: TextView = v.findViewById(R.id.desc)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.row_tx, parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, position: Int) {
            val r = items[position]
            val kind = if (r.deposit > 0) "واریز" else "برداشت"
            val amount = if (r.deposit > 0) r.deposit else r.withdraw
            h.head.text = "${r.date}  ${r.time ?: ""}  ·  $kind  ·  ص ${r.page}"
            val card = r.card?.let { " · کارت …${it.takeLast(4)}" } ?: ""
            h.money.text = "مبلغ ${"%,d".format(amount)} ریال · مانده ${r.balance?.let { "%,d".format(it) } ?: "?"}$card"
            h.desc.text = r.desc ?: r.text.take(80)
            h.check.setOnCheckedChangeListener(null)
            h.check.isChecked = r.key in selected
            h.check.setOnCheckedChangeListener { _, checked ->
                if (checked) selected.add(r.key) else selected.remove(r.key)
                count.text = "انتخاب‌شده: ${scan?.rows?.count { it.key in selected } ?: 0} سطر"
            }
            h.itemView.setOnClickListener { preview(r) }
        }
    }

    private fun preview(row: Row) {
        val src = source ?: return
        status.text = "در حال ساخت پیش‌نمایش…"
        io.execute {
            var bmp: Bitmap? = null
            try {
                ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        bmp = Renderer.renderPage(renderer, row.page - 1, 130)
                    }
                }
                bmp?.let { Renderer.paintHighlights(it, listOf(row.box), Renderer.pageWidthPoints(src, row.page - 1)) }
            } catch (e: Exception) {
                ui.post { status.text = "پیش‌نمایش ناموفق: ${e.message}" }
                return@execute
            }
            ui.post {
                status.text = ""
                val image = ImageView(this)
                image.setImageBitmap(bmp)
                image.adjustViewBounds = true
                image.setBackgroundColor(Color.WHITE)
                AlertDialog.Builder(this)
                    .setTitle("صفحه ${row.page}")
                    .setView(image)
                    .setPositiveButton("بستن", null)
                    .show()
            }
        }
    }

    private fun startExport() {
        val src = source
        val data = scan
        if (src == null || data == null) {
            toast("اول یک PDF انتخاب کن")
            return
        }
        val rows = data.rows.filter { it.key in selected }
        if (rows.isEmpty()) {
            toast("هیچ سطری انتخاب نشده")
            return
        }
        val byPage = rows.groupBy { it.page }.mapValues { e -> e.value.map { it.box } }
        val widths = Renderer.pageWidths(src, byPage.keys)
        val dpiValue = listOf(200, 300, 400)[dpi.selectedItemPosition]
        val marked = onlyMarked.isChecked

        shareZip.visibility = View.GONE
        sharePdf.visibility = View.GONE
        exportBar.visibility = View.VISIBLE
        exportBar.progress = 0
        status.text = "در حال ساخت خروجی…"

        io.execute {
            try {
                ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val (zip, pdf) = Renderer.export(
                        pfd = pfd,
                        pages = data.pages,
                        rowsByPage = byPage,
                        pageWidths = widths,
                        dpi = dpiValue,
                        onlyMarked = marked,
                        makePdf = true,
                        outDir = File(cacheDir, "out"),
                    ) { done, total ->
                        ui.post { exportBar.progress = done * 100 / maxOf(total, 1) }
                    }
                    zipOut = zip
                    pdfOut = pdf
                }
                ui.post {
                    exportBar.visibility = View.GONE
                    val z = zipOut?.length() ?: 0
                    val p = pdfOut?.length() ?: 0
                    status.text = "آماده شد: ZIP ${"%.1f".format(z / 1048576.0)}MB · PDF ${"%.1f".format(p / 1048576.0)}MB"
                    shareZip.visibility = View.VISIBLE
                    if (pdfOut != null) sharePdf.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                ui.post {
                    exportBar.visibility = View.GONE
                    status.text = "خروجی ناموفق: ${e.message}"
                }
            }
        }
    }

    private fun share(file: File?) {
        if (file == null || !file.exists()) return
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val mime = if (file.extension.equals("zip", true)) "application/zip" else "application/pdf"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "ارسال خروجی"))
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
