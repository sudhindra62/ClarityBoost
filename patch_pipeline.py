import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt', 'r') as f:
    content = f.read()

new_onImageComplete = """    suspend fun onImageComplete(jobId: String, outputFile: File) {
        // Save to gallery
        val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, "enhanced_$jobId").getOrNull()
        
        // Update Firestore
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri?.toString())
        
        // Send notification
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete cache file
        outputFile.delete()
        File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
    }"""

new_onVideoComplete = """    suspend fun onVideoComplete(jobId: String, outputFile: File) {
        val galleryUri = mediaStoreSaver.saveVideoToGallery(outputFile, "enhanced_video_$jobId").getOrNull()
        
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri?.toString())
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete both input temp and output cache files
        outputFile.delete()
        File(context.cacheDir, "video_in").listFiles()?.forEach { if (it.name.contains(jobId)) it.delete() }
        File(context.cacheDir, "video_out").listFiles()?.forEach { if (it.name.contains(jobId)) it.delete() }
    }"""

content = re.sub(r'    suspend fun onImageComplete.*?outputFile\.delete\(\)\s*\}', new_onImageComplete, content, flags=re.DOTALL)
content = re.sub(r'    suspend fun onVideoComplete.*?File\(context\.cacheDir,\s*"video_in/\$\{jobId\}_input\.mp4"\)\.delete\(\)\s*\}', new_onVideoComplete, content, flags=re.DOTALL)

with open('/app/applet/app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt', 'w') as f:
    f.write(content)
