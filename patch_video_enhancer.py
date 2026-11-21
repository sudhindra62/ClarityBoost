import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'r') as f:
    content = f.read()

old_constructor = """class LocalVideoEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoSceneAnalyzer: VideoSceneAnalyzer
) {"""

new_constructor = """class LocalVideoEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoSceneAnalyzer: VideoSceneAnalyzer,
    private val ffmpegFilterChain: FfmpegFilterChain,
    private val deviceCapabilityManager: DeviceCapabilityManager
) {"""
content = content.replace(old_constructor, new_constructor)

# enhance flow
old_enhance = """        withContext(Dispatchers.IO) {
            // Step 1: Validate
            val analysis = videoSceneAnalyzer.analyzeVideo(inputUri)
            
            val maxDuration = if (isPremium) 20_000L else 10_000L
            if (analysis.durationMs > maxDuration) {
                send(VideoProgress.Failed("Video too long. Max ${maxDuration / 1000}s for your plan."))
                return@withContext
            }

            // Step 2: Copy Uri to temp file (FFmpeg needs file path)
            val inputFile = copyUriToTempFile(inputUri, jobId)
            val outputFile = File(context.cacheDir, "video_out/${jobId}.mp4")
            outputFile.parentFile?.mkdirs()

            // Step 3: Build scale filter for >1080p
            val scaleFilter = if (analysis.width > 1920 || analysis.height > 1080) {
                "scale='min(1920,iw)':'min(1080,ih)':force_original_aspect_ratio=decrease,"
            } else ""

            // Step 4: Build complete filter
            val actualType = if (type == VideoEnhancementType.AUTO)
                FfmpegFilterChain.selectAutoType(analysis) else type
                
            if (actualType == VideoEnhancementType.STABILIZE) {
                send(VideoProgress.Processing(10, "Stabilizing video..."))
                val result = enhanceWithStabilization(inputFile, outputFile, jobId, analysis, threads)
                trySend(result)
                return@withContext
            }
                
            val filterChain = "$scaleFilter${FfmpegFilterChain.buildFilterChain(actualType, analysis)}"

            // Step 5: Build FFmpeg command
            val totalMs = analysis.durationMs.toFloat()
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, threads = threads)"""

new_enhance = """        withContext(Dispatchers.IO) {
            val profile = deviceCapabilityManager.getProfile()
            
            // Step 1: Validate
            val analysis = videoSceneAnalyzer.analyzeVideo(inputUri)
            
            val maxDuration = if (isPremium) 20_000L else 10_000L
            if (analysis.durationMs > maxDuration) {
                send(VideoProgress.Failed("Video too long. Max ${maxDuration / 1000}s for your plan."))
                return@withContext
            }

            // Step 2: Copy Uri to temp file (FFmpeg needs file path)
            val inputFile = copyUriToTempFile(inputUri, jobId)
            val outputFile = File(context.cacheDir, "video_out/${jobId}.mp4")
            outputFile.parentFile?.mkdirs()

            val maxResolution = profile.maxVideoResolution
            val threadCount = if (profile.useParallelProcessing) profile.maxThreads else 2

            // Step 3: Build scale filter for maxResolution
            val scaleFilter = when {
                analysis.width > maxResolution || analysis.height > maxResolution ->
                    "scale='min($maxResolution,iw)':'min($maxResolution,ih)':force_original_aspect_ratio=decrease,"
                else -> ""
            }

            // Step 4: Build complete filter
            val actualType = if (type == VideoEnhancementType.AUTO)
                ffmpegFilterChain.selectAutoType(analysis) else type
                
            if (actualType == VideoEnhancementType.STABILIZE) {
                send(VideoProgress.Processing(10, "Stabilizing video..."))
                val result = enhanceWithStabilization(inputFile, outputFile, jobId, analysis, threadCount)
                trySend(result)
                return@withContext
            }
                
            val baseFilterChain = ffmpegFilterChain.buildFilterChain(actualType, analysis, profile)
            val fullFilter = "$scaleFilter${baseFilterChain}"

            // Step 5: Build FFmpeg command
            val totalMs = analysis.durationMs.toFloat()
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, fullFilter, threadCount = threadCount)"""
content = content.replace(old_enhance, new_enhance)

# buildFfmpegCommand signature
old_buildFfmpeg = """    private fun buildFfmpegCommand(
        input: String,
        output: String,
        filterChain: String,
        useSoftware: Boolean = false,
        threads: Int = 4
    ): String {
        val encoder = if (useSoftware) "-c:v mpeg4 -q:v 3" else "-c:v h264_mediacodec -b:v 4M"
        return "-y -threads $threads -i $input -vf $filterChain $encoder -c:a copy -movflags +faststart $output"
    }"""

new_buildFfmpeg = """    private fun buildFfmpegCommand(
        input: String,
        output: String,
        filterChain: String,
        useSoftware: Boolean = false,
        threadCount: Int = 4
    ): String {
        val encoder = if (useSoftware) "-c:v mpeg4 -q:v 3" else "-c:v h264_mediacodec -b:v 4M"
        return "-y -threads $threadCount -i $input -vf $filterChain $encoder -c:a copy -movflags +faststart $output"
    }"""
content = content.replace(old_buildFfmpeg, new_buildFfmpeg)

# fallback for stabilize
old_fallback = """        if (!ReturnCode.isSuccess(detectSession.returnCode)) {
            val filterChain = FfmpegFilterChain.buildFilterChain(VideoEnhancementType.SHARPEN, analysis)
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, threads = threads)"""

new_fallback = """        if (!ReturnCode.isSuccess(detectSession.returnCode)) {
            val filterChain = ffmpegFilterChain.buildFilterChain(VideoEnhancementType.SHARPEN, analysis, deviceCapabilityManager.getProfile())
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, threadCount = threads)"""
content = content.replace(old_fallback, new_fallback)

# also fix enhanceWithStabilization internal buildFfmpegCommand call
old_stab_cmd = """        val transformCmd = buildFfmpegCommand(input.absolutePath, output.absolutePath, "vidstabtransform=input=${transformsFile.absolutePath}:zoom=1:smoothing=10,unsharp=5:5:0.8:3:3:0.4", threads = threads)"""
new_stab_cmd = """        val transformCmd = buildFfmpegCommand(input.absolutePath, output.absolutePath, "vidstabtransform=input=${transformsFile.absolutePath}:zoom=1:smoothing=10,unsharp=5:5:0.8:3:3:0.4", threadCount = threads)"""
content = content.replace(old_stab_cmd, new_stab_cmd)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'w') as f:
    f.write(content)

