import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/worker/VideoEnhancementWorker.kt', 'r') as f:
    content = f.read()

old_constructor = """@HiltWorker
class VideoEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localVideoEnhancer: LocalVideoEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder
) : CoroutineWorker(context, workerParams) {"""
new_constructor = """import com.clarityboost.app.data.enhancement.ProcessingThrottler
import android.os.Build

@HiltWorker
class VideoEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localVideoEnhancer: LocalVideoEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder,
    private val throttler: ProcessingThrottler
) : CoroutineWorker(context, workerParams) {"""
content = content.replace(old_constructor, new_constructor)

old_start = """    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: inputData.getString("inputUriString") ?: return@withContext Result.failure()"""

new_start = """    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: inputData.getString("inputUriString") ?: return@withContext Result.failure()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val status = throttler.getThermalStatus()
            if (status == ProcessingThrottler.ThermalStatus.CRITICAL) {
                localProcessingPipeline.onJobFailed(jobId, "Device too hot, credit refunded")
                return@withContext Result.failure(workDataOf("error" to "Device critical thermal state"))
            }
        }
        throttler.waitIfTooHot()
        val threads = throttler.getProcessingThreadCount()
"""
content = content.replace(old_start, new_start)

# I need to pass `threads` to FFmpeg. Where is the command? It's inside `localVideoEnhancer.enhance()`.
# So I should update `LocalVideoEnhancer` to take `threads` as a parameter.
old_enhance = """localVideoEnhancer.enhance(inputUri, enhancementType, jobId).collect {"""
new_enhance = """localVideoEnhancer.enhance(inputUri, enhancementType, jobId, threads = threads).collect {"""
content = content.replace(old_enhance, new_enhance)

with open('/app/applet/app/src/main/java/com/clarityboost/app/worker/VideoEnhancementWorker.kt', 'w') as f:
    f.write(content)
