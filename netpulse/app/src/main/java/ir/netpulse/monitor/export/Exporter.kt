package ir.netpulse.monitor.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import ir.netpulse.monitor.data.Plan
import ir.netpulse.monitor.domain.UsagePoint
import ir.netpulse.monitor.data.networkLabel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Exporter {

    fun exportCsv(context: Context, plan: Plan, points: List<UsagePoint>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val file = File(dir, "netpulse-${plan.id}-$stamp.csv")
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        file.bufferedWriter().use { writer ->
            writer.appendLine("plan,hour_start_utc,network,bytes")
            for (p in points.sortedBy { it.hourStart }) {
                writer.appendLine("${plan.name},${iso.format(Date(p.hourStart))},${networkLabel(p.network)},${p.bytes}")
            }
        }
        return file
    }

    fun share(context: Context, file: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "خروجی گزارش"))
    }
}
