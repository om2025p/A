package ir.netpulse.monitor

import android.app.Application
import ir.netpulse.monitor.data.AndroidUsageSource
import ir.netpulse.monitor.data.AppDatabase
import ir.netpulse.monitor.data.Prefs
import ir.netpulse.monitor.data.UsageRepository
import ir.netpulse.monitor.work.Notifier
import ir.netpulse.monitor.work.SampleWorker

class NetPulseApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.get(this)
        val prefs = Prefs(this)
        graph = Graph(
            db = db,
            prefs = prefs,
            repository = UsageRepository(this, db, AndroidUsageSource(this), prefs),
        )
        Notifier.ensureChannel(this)
        SampleWorker.schedule(this)
    }

    data class Graph(
        val db: AppDatabase,
        val prefs: Prefs,
        val repository: UsageRepository,
    )

    companion object {
        var graph: Graph? = null
            private set
    }
}
