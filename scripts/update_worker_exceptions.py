worker_path = r"app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt"
with open(worker_path, "r", encoding="utf-8") as f:
    text = f.read()

# Update catch block from Throwable to distinct OutOfMemoryError and Exception
old_catches = """        } catch (e: CancellationException) {
            android.util.Log.w(aiLogTag, "Worker cancelled jobId=$jobId")
            val refunded = localProcessingPipeline.onJobFailed(jobId, "Enhancement cancelled by user")
            Result.failure(workDataOf("error" to "Enhancement cancelled", "creditRefunded" to refunded))
        } catch (t: Throwable) {
            val errorMsg = t.message ?: "Unexpected failure during enhancement"
            android.util.Log.e(aiLogTag, "Worker crashed unexpectedly jobId=$jobId reason=$errorMsg", t)
            val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
            Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
        }"""

new_catches = """        } catch (e: CancellationException) {
            android.util.Log.w(aiLogTag, "Worker cancelled jobId=$jobId")
            val refunded = localProcessingPipeline.onJobFailed(jobId, "Enhancement cancelled by user")
            Result.failure(workDataOf("error" to "Enhancement cancelled", "creditRefunded" to refunded))
        } catch (e: OutOfMemoryError) {
            android.util.Log.e(aiLogTag, "Worker encountered fatal OutOfMemoryError jobId=$jobId", e)
            val refunded = localProcessingPipeline.onJobFailed(jobId, "Out of memory during enhancement")
            Result.failure(workDataOf("error" to "Device ran out of memory during enhancement", "creditRefunded" to refunded))
        } catch (e: Exception) {
            val errorMsg = e.message ?: "Unexpected failure during enhancement"
            android.util.Log.e(aiLogTag, "Worker crashed unexpectedly jobId=$jobId reason=$errorMsg", e)
            val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
            Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
        }"""

text = text.replace(old_catches, new_catches)

# Update onImageComplete catch block inside onSuccess
old_save_catch = """                    val galleryUri = try {
                        localProcessingPipeline.onImageComplete(jobId, outputFile)
                    } catch (error: Throwable) {
                        android.util.Log.e(aiLogTag, "Worker failed while saving output jobId=$jobId reason=${error.message}", error)
                        return@fold Result.failure(workDataOf("error" to (error.message ?: "Failed to save enhanced image to gallery")))
                    }"""

new_save_catch = """                    val galleryUri = try {
                        localProcessingPipeline.onImageComplete(jobId, outputFile)
                    } catch (error: Exception) {
                        val saveError = error.message ?: "Failed to save enhanced image to gallery"
                        android.util.Log.e(aiLogTag, "Worker failed while saving output jobId=$jobId reason=$saveError", error)
                        val refunded = localProcessingPipeline.onJobFailed(jobId, saveError)
                        return@fold Result.failure(workDataOf("error" to saveError, "creditRefunded" to refunded))
                    }"""

text = text.replace(old_save_catch, new_save_catch)

with open(worker_path, "w", encoding="utf-8") as f:
    f.write(text)

print("ImageEnhancementWorker updated with specific exception handling and single failure delegation")
