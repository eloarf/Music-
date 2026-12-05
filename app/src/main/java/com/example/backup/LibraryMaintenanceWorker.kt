package com.example.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.PersonalMusicApp
import java.util.concurrent.TimeUnit

class LibraryMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val container = (applicationContext as PersonalMusicApp).container
            container.scanner.reconcileSafSongs()
            container.analyticsRepository.recomputeAllDailySummaries()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "personal_music_daily_maintenance"
        private const val ONETIME_WORK_NAME = "personal_music_manual_maintenance"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<LibraryMaintenanceWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runOnceNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<LibraryMaintenanceWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
