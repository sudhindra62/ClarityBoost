package com.clarityboost.app.utils

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageUsageTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore
) {
    fun getLocalCacheSize(): Long {
        return getFolderSize(context.cacheDir)
    }
    
    private fun getFolderSize(file: File): Long {
        var size: Long = 0
        if (file.isDirectory) {
            val children = file.listFiles()
            if (children != null) {
                for (child in children) {
                    size += getFolderSize(child)
                }
            }
        } else {
            size = file.length()
        }
        return size
    }

    fun getCloudStorageUsed(userId: String): Flow<Long> = callbackFlow {
        // Zero-Image-Egress Policy: User media is never uploaded to cloud storage (0 bytes used)
        trySend(0L)
        awaitClose {}
    }

    suspend fun getCloudStorageUsedOnce(userId: String): Long {
        // Zero-Image-Egress Policy: Always 0 bytes
        return 0L
    }

    fun getCacheSizeFormatted(): String {
        return formatSize(getLocalCacheSize())
    }

    fun formatSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }

    suspend fun updateCloudStorageUsed(userId: String, bytesAdded: Long) {
        // Zero-Image-Egress Policy: No-op; media is never stored in the cloud
    }
}
