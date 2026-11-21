import re
import os

pipeline_path = r"app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt"
with open(pipeline_path, "r", encoding="utf-8") as f:
    text = f.read()

# 1. Update onJobStarted
old_started = """    suspend fun onJobStarted(jobId: String) {
        historyRepo.updateJobStatus(jobId, "processing")
        android.util.Log.i(aiLogTag, "Job status transitioned to processing jobId=$jobId")
    }"""
new_started = """    suspend fun onJobStarted(jobId: String) {
        historyRepo.updateJobStatus(jobId, "processing")
        cleanupStaleCacheFiles(setOf(jobId))
        android.util.Log.i(aiLogTag, "Job status transitioned to processing jobId=$jobId")
    }"""
text = text.replace(old_started, new_started, 1)

# 2. Update onImageComplete
old_complete = """    suspend fun onImageComplete(jobId: String, outputFile: File): Uri {
        // Save to gallery
        val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, "enhanced_$jobId.jpg").getOrElse { error ->
            android.util.Log.e(aiLogTag, "Output save failed jobId=$jobId reason=${error.message}", error)
            onJobFailed(jobId, error.message ?: "Failed to save enhanced image to gallery")
            throw error
        }
        android.util.Log.i(aiLogTag, "Output save succeeded jobId=$jobId uri=$galleryUri")
        
        // Update Firestore
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri.toString())
        
        // Send notification
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete cache file
        outputFile.delete()
        File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
        File(context.cacheDir, "enhanced/${jobId}.png").delete()
        return galleryUri
    }"""

new_complete = """    suspend fun onImageComplete(jobId: String, outputFile: File): Uri {
        if (!outputFile.exists() || !outputFile.canRead() || outputFile.length() == 0L) {
            val err = "Generated output file is missing, unreadable, or empty"
            onJobFailed(jobId, err)
            throw java.io.IOException(err)
        }

        // Save to gallery
        val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, "enhanced_$jobId.jpg").getOrElse { error ->
            android.util.Log.e(aiLogTag, "Output save failed jobId=$jobId reason=${error.message}", error)
            onJobFailed(jobId, error.message ?: "Failed to save enhanced image to gallery")
            throw error
        }
        android.util.Log.i(aiLogTag, "Output save succeeded jobId=$jobId uri=$galleryUri")
        
        // Update Room and Firestore
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri.toString())
        
        // Send notification
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete cache file
        try {
            outputFile.delete()
            File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
            File(context.cacheDir, "enhanced/${jobId}.png").delete()
        } catch (_: Exception) {}
        return galleryUri
    }"""
text = text.replace(old_complete, new_complete, 1)

# 3. Update onJobFailed to return Boolean (refundSuccess)
old_failed = """    suspend fun onJobFailed(jobId: String, error: String) {
        historyRepo.updateJobStatus(jobId, "failed", errorMessage = error)
        getCurrentUserId()?.let { userId ->
            creditManager.refundCredit(userId = userId)
        }
        notificationBuilder.buildEnhancementFailedNotification(jobId, error)
        File(context.cacheDir, "enhanced/${jobId}.png").delete()
        File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
    }"""

new_failed = """    suspend fun onJobFailed(jobId: String, error: String): Boolean {
        val isCancelled = error.contains("cancel", ignoreCase = true)
        val finalStatus = if (isCancelled) "cancelled" else "failed"
        historyRepo.updateJobStatus(jobId, finalStatus, errorMessage = error)

        var refundSuccess = false
        getCurrentUserId()?.let { userId ->
            try {
                creditManager.refundCredit(userId = userId)
                refundSuccess = true
                android.util.Log.i(aiLogTag, "Credit refunded for user=$userId on job=$jobId")
            } catch (e: Exception) {
                android.util.Log.w(aiLogTag, "Credit refund failed: ${e.message}")
            }
        }
        notificationBuilder.buildEnhancementFailedNotification(jobId, error)
        try {
            File(context.cacheDir, "enhanced/${jobId}.png").delete()
            File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
        } catch (_: Exception) {}
        return refundSuccess
    }"""
text = text.replace(old_failed, new_failed, 1)

with open(pipeline_path, "w", encoding="utf-8") as f:
    f.write(text)

print("LocalProcessingPipeline updated successfully")
