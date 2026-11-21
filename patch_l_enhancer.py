import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'r') as f:
    content = f.read()

# 1. Add enhanceWithStabilization
method = """
    private fun enhanceWithStabilization(inputFile: File, outputFile: File, jobId: String, analysis: VideoAnalysis): VideoProgress {
        val transformsFile = File(context.cacheDir, "vidstab_${jobId}.trf")
        val detectCmd = "-y -i ${inputFile.absolutePath} -vf vidstabdetect=shakiness=5:accuracy=9:result=${transformsFile.absolutePath} -f null -"
        val detectSession = FFmpegKit.execute(detectCmd)
        
        if (!ReturnCode.isSuccess(detectSession.returnCode)) {
            val filterChain = FfmpegFilterChain.buildFilterChain(VideoEnhancementType.SHARPEN, analysis)
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain)
            val session = FFmpegKit.execute(command)
            return if (ReturnCode.isSuccess(session.returnCode)) VideoProgress.Complete(outputFile) else VideoProgress.Failed("Fallback failed")
        }
        
        val stabilizeFilter = "vidstabtransform=smoothing=10:crop=black:input=${transformsFile.absolutePath}," +
            "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=1.0," +
            "eq=contrast=1.1:saturation=1.1," +
            "deflicker=size=3:mode=am"
            
        val stabilizeCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, stabilizeFilter)
        val stabilizeSession = FFmpegKit.execute(stabilizeCmd)
        transformsFile.delete()
        
        return if (ReturnCode.isSuccess(stabilizeSession.returnCode))
            VideoProgress.Complete(outputFile)
        else
            VideoProgress.Failed("Stabilization failed")
    }
"""

if "private fun enhanceWithStabilization" not in content:
    pos = content.rfind("}")
    if pos != -1:
        content = content[:pos] + method + content[pos:]

# 2. Update enhance() to use STABILIZE
old_enhance_mid = """            // Step 4: Build complete filter
            val actualType = if (type == VideoEnhancementType.AUTO)
                FfmpegFilterChain.selectAutoType(analysis) else type
                
            val filterChain = "$scaleFilter${FfmpegFilterChain.buildFilterChain(actualType, analysis)}"

            // Step 5: Build FFmpeg command"""

new_enhance_mid = """            // Step 4: Build complete filter
            val actualType = if (type == VideoEnhancementType.AUTO)
                FfmpegFilterChain.selectAutoType(analysis) else type
                
            if (actualType == VideoEnhancementType.STABILIZE) {
                send(VideoProgress.Processing(10, "Stabilizing video..."))
                val result = enhanceWithStabilization(inputFile, outputFile, jobId, analysis)
                trySend(result)
                return@withContext
            }
                
            val filterChain = "$scaleFilter${FfmpegFilterChain.buildFilterChain(actualType, analysis)}"

            // Step 5: Build FFmpeg command"""

if old_enhance_mid in content:
    content = content.replace(old_enhance_mid, new_enhance_mid)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'w') as f:
    f.write(content)
