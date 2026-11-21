import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'r') as f:
    content = f.read()

old_enhance_sig = """    suspend fun enhance(
        inputUri: Uri,
        type: VideoEnhancementType,
        jobId: String,
        isPremium: Boolean = false
    ): Flow<VideoProgress> = channelFlow {"""
new_enhance_sig = """    suspend fun enhance(
        inputUri: Uri,
        type: VideoEnhancementType,
        jobId: String,
        isPremium: Boolean = false,
        threads: Int = 4
    ): Flow<VideoProgress> = channelFlow {"""
content = content.replace(old_enhance_sig, new_enhance_sig)

old_build_cmd = """    private fun buildFfmpegCommand(
        input: String, output: String, filterChain: String, useSoftware: Boolean = false
    ): String {"""
new_build_cmd = """    private fun buildFfmpegCommand(
        input: String, output: String, filterChain: String, useSoftware: Boolean = false, threads: Int = 4
    ): String {"""
content = content.replace(old_build_cmd, new_build_cmd)

old_cmd = """        val encoder = if (useMpeg4) "-c:v mpeg4 -q:v 3" else "-c:v h264_mediacodec -b:v 4M"
        return "-y -i $input -vf $filterChain $encoder -c:a copy -movflags +faststart $output\""""
new_cmd = """        val encoder = if (useMpeg4) "-c:v mpeg4 -q:v 3" else "-c:v h264_mediacodec -b:v 4M"
        return "-y -i $input -threads $threads -vf $filterChain $encoder -c:a copy -movflags +faststart $output\""""
# I don't need `\"`, just `"`
old_cmd = '        return "-y -i $input -vf $filterChain $encoder -c:a copy -movflags +faststart $output"'
new_cmd = '        return "-y -i $input -threads $threads -vf $filterChain $encoder -c:a copy -movflags +faststart $output"'
content = content.replace(old_cmd, new_cmd)


content = content.replace("val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain)", 
                          "val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, threads = threads)")
content = content.replace("val fallbackCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, useSoftware=true)",
                          "val fallbackCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, useSoftware=true, threads = threads)")

old_stab_sig = """    private fun enhanceWithStabilization(inputFile: File, outputFile: File, jobId: String, analysis: VideoAnalysis): VideoProgress {"""
new_stab_sig = """    private fun enhanceWithStabilization(inputFile: File, outputFile: File, jobId: String, analysis: VideoAnalysis, threads: Int): VideoProgress {"""
content = content.replace(old_stab_sig, new_stab_sig)

content = content.replace("val stabilizeCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, stabilizeFilter)",
                          "val stabilizeCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, stabilizeFilter, threads = threads)")
                          
content = content.replace("val result = enhanceWithStabilization(inputFile, outputFile, jobId, analysis)",
                          "val result = enhanceWithStabilization(inputFile, outputFile, jobId, analysis, threads)")

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'w') as f:
    f.write(content)
