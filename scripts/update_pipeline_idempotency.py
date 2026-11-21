pipeline_path = r"app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt"
with open(pipeline_path, "r", encoding="utf-8") as f:
    text = f.read()

# Add finalizedJobFailures set to class body
class_decl = """class LocalProcessingPipeline @Inject constructor(
    private val historyRepo: ProcessingHistoryRepository,
    private val mediaStoreSaver: MediaStoreSaver,
    private val notificationBuilder: NotificationBuilder,
    private val creditManager: CreditManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    private val aiLogTag = "ClarityBoostAI\""""

new_class_decl = """class LocalProcessingPipeline @Inject constructor(
    private val historyRepo: ProcessingHistoryRepository,
    private val mediaStoreSaver: MediaStoreSaver,
    private val notificationBuilder: NotificationBuilder,
    private val creditManager: CreditManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    private val aiLogTag = "ClarityBoostAI"
    private val finalizedJobFailures = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()"""

text = text.replace(class_decl, new_class_decl, 1)

# Update onImageComplete: match extension accurately and do NOT call onJobFailed inside onImageComplete
old_on_image = """    suspend fun onImageComplete(jobId: String, outputFile: File): Uri {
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

new_on_image = """    suspend fun onImageComplete(jobId: String, outputFile: File): Uri {
        if (!outputFile.exists() || !outputFile.canRead() || outputFile.length() == 0L) {
            val err = "Generated output file is missing, unreadable, or empty (size=${outputFile.length()})"
            throw java.io.IOException(err)
        }

        // Determine matching file extension and display name without lossy conversion
        val extension = if (outputFile.extension.equals("png", true)) "png" else "jpg"
        val displayName = "enhanced_${jobId}.${extension}"

        // Save to gallery
        val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, displayName).getOrElse { error ->
            android.util.Log.e(aiLogTag, "Output save failed jobId=$jobId reason=${error.message}", error)
            throw error
        }
        android.util.Log.i(aiLogTag, "Output save succeeded jobId=$jobId uri=$galleryUri format=$extension")
        
        // Update Room and Firestore
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri.toString())
        
        // Send notification
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete cache working files safely
        try {
            outputFile.delete()
            File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
            File(context.cacheDir, "enhanced/${jobId}.png").delete()
        } catch (_: Exception) {}
        return galleryUri
    }"""

text = text.replace(old_on_image, new_on_image, 1)

# Update onJobFailed with exactly-once refund guard
old_on_failed = """    suspend fun onJobFailed(jobId: String, error: String): Boolean {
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

new_on_failed = """    suspend fun onJobFailed(jobId: String, error: String): Boolean {
        val isCancelled = error.contains("cancel", ignoreCase = true)
        val finalStatus = if (isCancelled) "cancelled" else "failed"
        historyRepo.updateJobStatus(jobId, finalStatus, errorMessage = error)

        // Exactly-once idempotency guard: only refund once per jobId
        val shouldAttemptRefund = finalizedJobFailures.add(jobId)
        var refundSuccess = false

        if (shouldAttemptRefund) {
            getCurrentUserId()?.let { userId ->
                if (userId.isNotBlank() && userId != "guest" && userId != "guest_user") {
                    val refundResult = creditManager.refundCredit(userId = userId)
                    if (refundResult.isSuccess) {
                        refundSuccess = true
                        android.util.Log.i(aiLogTag, "Credit successfully refunded for user=$userId on job=$jobId")
                    } else {
                        android.util.Log.w(aiLogTag, "Credit refund not completed: ${refundResult.exceptionOrNull()?.message}")
                    }
                }
            }
        } else {
            android.util.Log.i(aiLogTag, "Failure/refund already finalized for jobId=$jobId; skipping duplicate refund")
        }

        notificationBuilder.buildEnhancementFailedNotification(jobId, error)
        try {
            File(context.cacheDir, "enhanced/${jobId}.png").delete()
            File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
        } catch (_: Exception) {}
        return refundSuccess
    }"""

text = text.replace(old_on_failed, new_on_failed, 1)

with open(pipeline_path, "w", encoding="utf-8") as f:
    f.write(text)

print("LocalProcessingPipeline updated with idempotent refund and single failure path")
