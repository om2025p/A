package ir.imana.messenger.outbox

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ir.imana.messenger.di.ServiceLocator

class RecoveryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = try {
        ServiceLocator.get(applicationContext).outbox.recover()
        Result.success()
    } catch (_: Throwable) {
        Result.retry()
    }
}
