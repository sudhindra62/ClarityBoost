package com.clarityboost.app.worker

import android.content.Context
import android.os.Bundle
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.clarityboost.app.utils.CacheCleanupManager
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class FileCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val cacheCleanupManager: CacheCleanupManager,
    private val analytics: FirebaseAnalytics
) : CoroutineWorker(context, params) {

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun doWork(): Result {
        return try {
            var totalFreed = 0L
            
            // Delete old temp files older than 24 hours
            val oldFiles = cacheCleanupManager.getOldTempFiles()
            for (file in oldFiles) {
                val size = file.length()
                if (file.delete()) {
                    totalFreed += size
                }
            }
            
            // Delete Coil cache entries older than 30 days
            val coilCacheDir = applicationContext.imageLoader.diskCache?.directory?.toFile()
            if (coilCacheDir != null && coilCacheDir.exists()) {
                val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                coilCacheDir.listFiles()?.forEach { file ->
                    if (file.lastModified() < thirtyDaysAgo) {
                        val size = file.length()
                        if (file.delete()) {
                            totalFreed += size
                        }
                    }
                }
            }

            // Log cleanup stats to Firebase Analytics
            val bundle = Bundle().apply {
                putLong("freed_bytes", totalFreed)
            }
            analytics.logEvent("cache_cleanup_run", bundle)

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure()
        }
    }
}

fun scheduleCacheCleanup(context: Context) {
    val constraints = androidx.work.Constraints.Builder()
        .setRequiresDeviceIdle(true)
        .setRequiresCharging(true)
        .build()
        
    val request = PeriodicWorkRequestBuilder<FileCleanupWorker>(7, TimeUnit.DAYS)
        .setConstraints(constraints)
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "FileCleanupWorker", 
        ExistingPeriodicWorkPolicy.KEEP, 
        request
    )
}
