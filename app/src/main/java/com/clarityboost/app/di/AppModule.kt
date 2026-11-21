package com.clarityboost.app.di

import android.content.Context
import com.clarityboost.app.domain.media.ImageEnhancer
import com.clarityboost.app.domain.media.VideoProcessor
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    
    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager {
        return WorkManager.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): com.clarityboost.app.data.local.AppDatabase {
        return androidx.room.Room.databaseBuilder(
            context,
            com.clarityboost.app.data.local.AppDatabase::class.java,
            com.clarityboost.app.data.local.AppDatabase.DATABASE_NAME
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    @Singleton
    fun provideEnhancementJobDao(database: com.clarityboost.app.data.local.AppDatabase): com.clarityboost.app.data.local.dao.EnhancementJobDao {
        return database.enhancementJobDao()
    }
    
    /* 
     * --- WORK MANAGER SETUP INSTRUCTIONS ---
     * 1. Register UploadWorker with Hilt WorkerFactory: Done via @HiltWorker on UploadWorker.kt
     * 2. HiltWorkerFactory configuration: Implemented in ClarityBoostApp.kt using Configuration.Provider
     * 
     * 3. How to enqueue and observe WorkManager progress in a ViewModel:
     * 
     * @HiltViewModel
     * class MyViewModel @Inject constructor(
     *     @ApplicationContext private val context: Context
     * ) : ViewModel() {
     * 
     *     fun startUpload(jobId: String, fileUri: String) {
     *         val constraints = Constraints.Builder()
     *             .setRequiredNetworkType(NetworkType.CONNECTED)
     *             .setRequiresBatteryNotLow(true)
     *             .build()
     *             
     *         val uploadWorkRequest = OneTimeWorkRequestBuilder<UploadWorker>()
     *             .setConstraints(constraints)
     *             .setInputData(workDataOf("jobId" to jobId, "fileUri" to fileUri))
     *             .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
     *             .build()
     *             
     *         WorkManager.getInstance(context).enqueue(uploadWorkRequest)
     *         
     *         // Observe progress
     *         WorkManager.getInstance(context)
     *             .getWorkInfoByIdLiveData(uploadWorkRequest.id)
     *             .observeForever { workInfo ->
     *                 if (workInfo != null && workInfo.state == WorkInfo.State.RUNNING) {
     *                     val progress = workInfo.progress.getFloat("progress", 0f)
     *                     // Update UI state with progress
     *                 }
     *             }
     *     }
     * }
     */

    @Provides
    @Singleton
    fun provideImageEnhancer(
        @ApplicationContext context: Context,
        localImageEnhancer: com.clarityboost.app.data.enhancement.LocalImageEnhancer,
        mediaStoreSaver: com.clarityboost.app.utils.MediaStoreSaver
    ): ImageEnhancer {
        return ImageEnhancer(context, localImageEnhancer, mediaStoreSaver)
    }

    @Provides
    @Singleton
    fun provideVideoProcessor(
        @ApplicationContext context: Context,
        localVideoEnhancer: com.clarityboost.app.data.enhancement.LocalVideoEnhancer
    ): VideoProcessor {
        return VideoProcessor(context, localVideoEnhancer)
    }

    @Provides
    @Singleton
    fun provideEnhancementAlgorithms(): com.clarityboost.app.data.enhancement.EnhancementAlgorithms {
        return com.clarityboost.app.data.enhancement.EnhancementAlgorithms
    }
}
