package com.ytwatchnext.tv

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class HistorySyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = PrefsManager(applicationContext)
        if (!prefs.isLoggedIn()) return Result.success()
        return try {
            YouTubeHistorySync.runOnce(applicationContext, prefs)
            Result.success()
        } catch (e: Exception) {
            Log.w("YTHistory", "Sincronización fallida", e)
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "yt_history_sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<HistorySyncWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
