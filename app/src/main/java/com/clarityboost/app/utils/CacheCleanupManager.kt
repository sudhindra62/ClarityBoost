package com.clarityboost.app.utils

import android.content.Context
import coil.imageLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import coil.annotation.ExperimentalCoilApi

@OptIn(ExperimentalCoilApi::class)
@Singleton
class CacheCleanupManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun clearImageCache(): Result<Long> {
        return try {
            var freed: Long = 0
            val diskCache = context.imageLoader.diskCache
            if (diskCache != null) {
                freed += diskCache.size
                diskCache.clear()
            }
            Result.success(freed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearVideoCache(): Result<Long> {
        return try {
            val videoCacheDir = File(context.cacheDir, "compressed_videos")
            val size = getFolderSize(videoCacheDir)
            if (videoCacheDir.exists()) {
                videoCacheDir.deleteRecursively()
            }
            Result.success(size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearAllCache(): Result<Long> {
        return try {
            var totalFreed: Long = 0
            val imgRes = clearImageCache()
            if (imgRes.isSuccess) {
                totalFreed += imgRes.getOrDefault(0L)
            }
            val vidRes = clearVideoCache()
            if (vidRes.isSuccess) {
                totalFreed += vidRes.getOrDefault(0L)
            }
            
            // Clear other temp folders
            val tempDir = context.cacheDir
            if (tempDir.exists() && tempDir.isDirectory) {
                tempDir.listFiles()?.forEach { file ->
                    if (file.isFile && (file.name.startsWith("comp_") || 
                        file.name.startsWith("compressed_") || 
                        file.name.startsWith("thumb_") || 
                        file.name.startsWith("enhanced_") ||
                        file.name.startsWith("share_"))) {
                        val size = file.length()
                        if (file.delete()) {
                            totalFreed += size
                        }
                    }
                }
            }

            Result.success(totalFreed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getOldTempFiles(): List<File> {
        val oldFiles = mutableListOf<File>()
        val oneDayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        
        val tempDir = context.cacheDir
        if (tempDir.exists() && tempDir.isDirectory) {
            traverseAndFindOld(tempDir, oneDayAgo, oldFiles)
        }
        return oldFiles
    }
    
    private fun traverseAndFindOld(dir: File, threshold: Long, result: MutableList<File>) {
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                traverseAndFindOld(file, threshold, result)
            } else {
                if (file.lastModified() < threshold) {
                    result.add(file)
                }
            }
        }
    }

    fun getFolderSize(file: File): Long {
        var size: Long = 0
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                size += getFolderSize(child)
            }
        } else {
            size = file.length()
        }
        return size
    }

    fun enforceStorageLimits() {
        val enhancedDir = File(context.cacheDir, "enhanced")
        val videoOutDir = File(context.cacheDir, "video_out")
        val videoInDir = File(context.cacheDir, "video_in")
        
        var enhancedSize = if (enhancedDir.exists()) getFolderSize(enhancedDir) else 0L
        val limit = 100L * 1024 * 1024
        val targetSize = 50L * 1024 * 1024
        
        if (enhancedSize > limit) {
            val allFiles = enhancedDir.listFiles()?.toMutableList() ?: mutableListOf()
            allFiles.sortBy { it.lastModified() }
            for (file in allFiles) {
                if (enhancedSize <= targetSize) break
                val size = file.length()
                if (file.delete()) {
                    enhancedSize -= size
                }
            }
        }
    }
    fun cleanInputTempFile(uri: android.net.Uri) {
        val filePath = uri.path ?: return
        val file = File(filePath)
        // Only delete if it's inside our cache directory
        if (file.absolutePath.startsWith(context.cacheDir.absolutePath)) {
            if (file.exists()) {
                file.delete()
            }
        }
    }
}
