with open('app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt', 'r', encoding='utf-8') as f:
    content = f.read()

# Replace doWork
old_start = """    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: return@withContext Result.failure()
        val enhancementTypeStr = inputData.getString("enhancementType") ?: "AUTO"
        val inputUri = Uri.parse(inputUriString)
        val enhancementType = EnhancementType.valueOf(enhancementTypeStr)
        android.util.Log.i(aiLogTag, "Worker started jobId=$jobId type=${enhancementType.name}")

        try {
            setForeground(createForegroundInfo("Preparing AI models..."))
            setProgress(workDataOf("progress" to 10, "stage" to "Preparing AI models..."))"""

new_start = """    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: return@withContext Result.failure()
        val enhancementTypeStr = inputData.getString("enhancementType") ?: "AUTO"
        val inputUri = Uri.parse(inputUriString)
        val enhancementType = EnhancementType.valueOf(enhancementTypeStr)
        val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 1000
        android.util.Log.i(aiLogTag, "Worker started jobId=$jobId notifId=$notifId type=${enhancementType.name}")

        try {
            // Update Room DB status to processing immediately
            localProcessingPipeline.onJobStarted(jobId)
            setForeground(createForegroundInfo("Preparing AI models...", notifId))
            setProgress(workDataOf("progress" to 10, "stage" to "Preparing AI models..."))"""

content = content.replace(old_start, new_start, 1)

# In onProgress callback:
old_prog = """                    try {
                        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        val notif = notificationBuilder.buildUploadProgressNotification(progress / 100f, stage)
                        nm.notify(NOTIF_ID, notif)
                    } catch (_: Exception) {}"""

new_prog = """                    try {
                        localProcessingPipeline.onJobProgress(jobId, progress)
                        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        val notif = notificationBuilder.buildUploadProgressNotification(progress / 100f, stage)
                        nm.notify(notifId, notif)
                    } catch (_: Exception) {}"""

content = content.replace(old_prog, new_prog, 1)

# In finally:
old_fin = """        } finally {
            try {
                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIF_ID)
            } catch (_: Exception) {}
        }"""

new_fin = """        } finally {
            try {
                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(notifId)
            } catch (_: Exception) {}
        }"""

content = content.replace(old_fin, new_fin, 1)

# Replace getForegroundInfo
old_fg = """    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo("Enhancing your image...")
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val notification = notificationBuilder.buildUploadProgressNotification(0f, text)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }"""

new_fg = """    override suspend fun getForegroundInfo(): ForegroundInfo {
        val jobId = inputData.getString("jobId") ?: "default"
        val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 1000
        return createForegroundInfo("Enhancing your image...", notifId)
    }

    private fun createForegroundInfo(text: String, notifId: Int = NOTIF_ID): ForegroundInfo {
        val notification = notificationBuilder.buildUploadProgressNotification(0f, text)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }"""

content = content.replace(old_fg, new_fg, 1)

with open('app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt', 'w', encoding='utf-8') as f:
    f.write(content)
print("PATCH_WORKER_SUCCESS")
