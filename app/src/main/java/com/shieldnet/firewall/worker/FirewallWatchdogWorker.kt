package com.shieldnet.firewall.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shieldnet.firewall.FirewallApplication
import java.util.concurrent.TimeUnit

class FirewallWatchdogWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? FirewallApplication
            app?.container?.syncAllFirewallState()
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Watchdog sync failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "FirewallWatchdogWorker"
        private const val UNIQUE_WORK_NAME = "shieldnet_firewall_periodic_watchdog"

        fun enqueuePeriodic(context: Context) {
            try {
                val request = PeriodicWorkRequestBuilder<FirewallWatchdogWorker>(
                    15L,
                    TimeUnit.MINUTES
                ).build()

                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (e: Exception) {
                Log.w(TAG, "Could not enqueue periodic watchdog right now", e)
            }
        }
    }
}
