package com.clarityboost.app

import android.app.Application
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import com.clarityboost.app.notification.NotificationChannelManager
import com.clarityboost.app.utils.AppOpenTracker
import com.clarityboost.app.analytics.PerformanceTracker
import com.google.firebase.perf.metrics.Trace
import javax.inject.Inject
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.DelicateCoroutinesApi

@OptIn(DelicateCoroutinesApi::class)
@HiltAndroidApp
class ClarityBoostApp : Application(), ImageLoaderFactory, Configuration.Provider {
    
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var appOpenTracker: AppOpenTracker
    
    @Inject
    lateinit var appOpenAdManager: com.clarityboost.app.ads.AppOpenAdManager

    @Inject
    lateinit var performanceTracker: PerformanceTracker
    
    private var coldStartTrace: Trace? = null

    @Inject
    lateinit var deviceCapabilityManager: com.clarityboost.app.data.enhancement.DeviceCapabilityManager

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
    }

    override fun onCreate() {
        super.onCreate()
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            deviceCapabilityManager.registerThermalListener()
        }
        
        GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            try {
                com.clarityboost.app.diagnostics.core.StabilityDiagnosticsCenter.initialize(this@ClarityBoostApp)
            } catch (e: Throwable) { e.printStackTrace() }
        }
        
        GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                if (com.google.firebase.FirebaseApp.getApps(this@ClarityBoostApp).isEmpty()) {
                    com.google.firebase.FirebaseApp.initializeApp(this@ClarityBoostApp)
                }
            } catch (e: Throwable) { e.printStackTrace() }
            try { com.clarityboost.app.data.enhancement.SceneAnalyzer.initOpenCv() } catch (e: Throwable) {}
        }
        
        // StrictMode
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedSqlLiteObjects()
                    .detectLeakedClosableObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }
        
        // Cache cleanup
        GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val cleanupManager = com.clarityboost.app.utils.CacheCleanupManager(this@ClarityBoostApp)
                cleanupManager.enforceStorageLimits()
            } catch (e: Throwable) { e.printStackTrace() }
        }
        
        GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                NotificationChannelManager(this@ClarityBoostApp).createAllChannels()
            } catch (e: Throwable) { e.printStackTrace() }
        }

        GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                coldStartTrace = performanceTracker.startTrace("app_cold_start")
            } catch (e: Throwable) { e.printStackTrace() }
        }

        // Schedule business metrics logging on a background thread to prevent ANR on cold start
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val constraints = androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                    .build()
                val workRequest = androidx.work.PeriodicWorkRequestBuilder<com.clarityboost.app.worker.BusinessMetricsWorker>(24, java.util.concurrent.TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                androidx.work.WorkManager.getInstance(this@ClarityBoostApp).enqueueUniquePeriodicWork(
                    com.clarityboost.app.worker.BusinessMetricsWorker.WORK_NAME,
                    androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                    workRequest
                )
            } catch (e: Throwable) { e.printStackTrace() }
        }
        
        try {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(appOpenTracker)
        } catch (e: Throwable) { e.printStackTrace() }
    }

    fun stopColdStartTrace() {
        performanceTracker.stopTrace(coldStartTrace)
        coldStartTrace = null
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
            
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(this.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50L * 1024 * 1024) // 50MB
                    .build()
            }
            .respectCacheHeaders(false) // Cache enhanced images aggressively
            .build()
    }
}
