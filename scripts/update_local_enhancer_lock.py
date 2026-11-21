import re

enhancer_path = r"app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt"
with open(enhancer_path, "r", encoding="utf-8") as f:
    text = f.read()

# Add imports
text = text.replace(
    "import kotlinx.coroutines.withContext",
    "import kotlinx.coroutines.withContext\nimport kotlinx.coroutines.sync.Mutex\nimport kotlinx.coroutines.sync.withLock"
)

# Add companion object with globalInferenceLock
class_decl = "class LocalImageEnhancer @Inject constructor("
new_class_decl = """class LocalImageEnhancer @Inject constructor("""

text = text.replace(
    "    private val aiLogTag = \"ClarityBoostAI\"",
    """    private val aiLogTag = "ClarityBoostAI"

    companion object {
        private val globalInferenceLock = Mutex()
    }"""
)

# Wrap enhance execution with globalInferenceLock.withLock
old_enhance_start = """    suspend fun enhance(
        inputUri: Uri,
        type: EnhancementType,
        jobId: String,
        onProgress: (suspend (progress: Int, stage: String) -> Unit)? = null
    ): Result<File> {
        return withContext(Dispatchers.Default) {
            runCatching {"""

new_enhance_start = """    suspend fun enhance(
        inputUri: Uri,
        type: EnhancementType,
        jobId: String,
        onProgress: (suspend (progress: Int, stage: String) -> Unit)? = null
    ): Result<File> {
        return withContext(Dispatchers.Default) {
            globalInferenceLock.withLock {
                runCatching {"""

text = text.replace(old_enhance_start, new_enhance_start)

# Add matching closing brace for withLock
old_enhance_end = """                bitmap.recycle()
                enhanced.recycle()

                outputFile
            }
        }
    }"""

new_enhance_end = """                bitmap.recycle()
                enhanced.recycle()

                outputFile
            }
            }
        }
    }"""

text = text.replace(old_enhance_end, new_enhance_end)

with open(enhancer_path, "w", encoding="utf-8") as f:
    f.write(text)

print("LocalImageEnhancer updated with globalInferenceLock Mutex")
