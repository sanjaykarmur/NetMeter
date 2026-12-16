package com.matrix.netmeter.data.archive

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.matrix.netmeter.NetMeterApp
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Once a day, copies settled days of Android's history into NetMeter's private archive, so they
 * survive Android's own rotation and keep app names after uninstalls. It does no network I/O,
 * runs only when the battery is not low, and is rescheduled by WorkManager after a reboot.
 */
class ArchiveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        (applicationContext as NetMeterApp).graph.repository.archiveInBackground()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: SecurityException) {
        Result.success() // Usage Access was revoked; nothing to do until it is granted again.
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    companion object {
        private const val WORK_NAME = "netmeter-history-archive"

        fun schedule(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ArchiveWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
