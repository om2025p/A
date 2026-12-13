package ir.netpulse.monitor.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ir.netpulse.monitor.NetPulseApp
import java.util.concurrent.TimeUnit

class SampleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        NetPulseApp.graph?.repository?.sampleAll()
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }

    companion object {
        const val NAME = "netpulse-sample"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SampleWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.NONE)
                .build()
            try {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } catch (e: IllegalStateException) {
                // WorkManager not initialized (e.g. unit-test environment); sampling still runs on app open.
            }
        }
    }
}
