import re

worker_path = r"app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt"
with open(worker_path, "r", encoding="utf-8") as f:
    text = f.read()

# Replace stopped return
old_stop = """            if (isStopped) {
                android.util.Log.w(aiLogTag, "Worker stopped/cancelled during processing jobId=$jobId")
                localProcessingPipeline.onJobFailed(jobId, "Enhancement cancelled")
                return@withContext Result.failure(workDataOf("error" to "Enhancement cancelled"))
            }"""

new_stop = """            if (isStopped) {
                android.util.Log.w(aiLogTag, "Worker stopped/cancelled during processing jobId=$jobId")
                val refunded = localProcessingPipeline.onJobFailed(jobId, "Enhancement cancelled")
                return@withContext Result.failure(workDataOf("error" to "Enhancement cancelled", "creditRefunded" to refunded))
            }"""
text = text.replace(old_stop, new_stop)

# Replace failure return
old_fail = """                onFailure = { error ->
                    android.util.Log.e(aiLogTag, "Worker failed jobId=$jobId reason=${error.message}", error)
                    localProcessingPipeline.onJobFailed(jobId, error.message ?: "Unknown error")
                    Result.failure(workDataOf("error" to (error.message ?: "Enhancement failed")))
                }"""

new_fail = """                onFailure = { error ->
                    val errorMsg = error.message ?: "Enhancement failed"
                    android.util.Log.e(aiLogTag, "Worker failed jobId=$jobId reason=$errorMsg", error)
                    val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
                    Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
                }"""
text = text.replace(old_fail, new_fail)

# Replace catch blocks
old_catches = """        } catch (e: CancellationException) {
            android.util.Log.w(aiLogTag, "Worker cancelled jobId=$jobId")
            localProcessingPipeline.onJobFailed(jobId, "Enhancement cancelled by user")
            Result.failure(workDataOf("error" to "Enhancement cancelled"))
        } catch (t: Throwable) {
            android.util.Log.e(aiLogTag, "Worker crashed unexpectedly jobId=$jobId reason=${t.message}", t)
            localProcessingPipeline.onJobFailed(jobId, t.message ?: "Unexpected failure during enhancement")
            Result.failure(workDataOf("error" to (t.message ?: "Unexpected enhancement failure")))
        }"""

new_catches = """        } catch (e: CancellationException) {
            android.util.Log.w(aiLogTag, "Worker cancelled jobId=$jobId")
            val refunded = localProcessingPipeline.onJobFailed(jobId, "Enhancement cancelled by user")
            Result.failure(workDataOf("error" to "Enhancement cancelled", "creditRefunded" to refunded))
        } catch (t: Throwable) {
            val errorMsg = t.message ?: "Unexpected failure during enhancement"
            android.util.Log.e(aiLogTag, "Worker crashed unexpectedly jobId=$jobId reason=$errorMsg", t)
            val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
            Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
        }"""
text = text.replace(old_catches, new_catches)

with open(worker_path, "w", encoding="utf-8") as f:
    f.write(text)

print("ImageEnhancementWorker updated successfully")
