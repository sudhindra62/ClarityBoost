with open('app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt', 'r', encoding='utf-8') as f:
    content = f.read()

target = "    suspend fun onImageComplete(jobId: String, outputFile: File): Uri {"

addition = """    suspend fun onJobStarted(jobId: String) {
        historyRepo.updateJobStatus(jobId, "processing")
        android.util.Log.i(aiLogTag, "Job status transitioned to processing jobId=$jobId")
    }

    suspend fun onJobProgress(jobId: String, progress: Int) {
        historyRepo.updateJob(jobId, mapOf("progress" to progress))
    }

    suspend fun onImageComplete(jobId: String, outputFile: File): Uri {"""

if target in content:
    content = content.replace(target, addition, 1)
    content = content.replace('File(context.cacheDir, "enhanced/${jobId}.jpg").delete()', 'File(context.cacheDir, "enhanced/${jobId}.jpg").delete()\n        File(context.cacheDir, "enhanced/${jobId}.png").delete()')
    fail_target = """        notificationBuilder.buildEnhancementFailedNotification(jobId, error)
    }"""
    fail_rep = """        notificationBuilder.buildEnhancementFailedNotification(jobId, error)
        File(context.cacheDir, "enhanced/${jobId}.png").delete()
        File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
    }

    fun cleanupStaleCacheFiles(activeJobIds: Set<String> = emptySet()) {
        try {
            val enhancedDir = File(context.cacheDir, "enhanced")
            if (enhancedDir.exists() && enhancedDir.isDirectory) {
                val now = System.currentTimeMillis()
                enhancedDir.listFiles()?.forEach { file ->
                    val isStale = (now - file.lastModified()) > 3600_000L
                    val matchesActive = activeJobIds.any { file.name.contains(it) }
                    if (isStale && !matchesActive) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {}
    }"""
    content = content.replace(fail_target, fail_rep, 1)
    with open('app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt', 'w', encoding='utf-8') as f:
        f.write(content)
    print("SUCCESS")
else:
    print("TARGET NOT FOUND")
