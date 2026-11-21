import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/utils/CacheCleanupManager.kt', 'r') as f:
    content = f.read()

new_enforce = """    fun enforceStorageLimits() {
        val enhancedDir = File(context.cacheDir, "enhanced")
        val videoOutDir = File(context.cacheDir, "video_out")
        val videoInDir = File(context.cacheDir, "video_in")
        
        var enhancedSize = if (enhancedDir.exists()) getFolderSize(enhancedDir) else 0L
        val limit = 100L * 1024 * 1024
        val targetSize = 50L * 1024 * 1024
        
        if (enhancedSize > limit) {
            val allFiles = enhancedDir.listFiles()?.toMutableList() ?: mutableListOf()
            allFiles.sortBy { it.lastModified() }
            for (file in allFiles) {
                if (enhancedSize <= targetSize) break
                val size = file.length()
                if (file.delete()) {
                    enhancedSize -= size
                }
            }
        }
    }"""

content = re.sub(r'    fun enforceStorageLimits\(\) \{.*?(?=    fun cleanInputTempFile)', new_enforce + "\n", content, flags=re.DOTALL)

with open('/app/applet/app/src/main/java/com/clarityboost/app/utils/CacheCleanupManager.kt', 'w') as f:
    f.write(content)
