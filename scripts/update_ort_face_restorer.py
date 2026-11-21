import re

face_path = r"app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt"
with open(face_path, "r", encoding="utf-8") as f:
    text = f.read()

# Add Mutex import if not present
if "import kotlinx.coroutines.sync.Mutex" not in text:
    text = text.replace("import kotlinx.coroutines.tasks.await", "import kotlinx.coroutines.tasks.await\nimport kotlinx.coroutines.sync.Mutex\nimport kotlinx.coroutines.sync.withLock")

# Add restorerMutex
old_class_head = """class OrtFaceRestorer @Inject constructor(
    private val modelAssetManager: ModelAssetManager
) {
    private val aiLogTag = "ClarityBoostAI"
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = "input\""""

new_class_head = """class OrtFaceRestorer @Inject constructor(
    private val modelAssetManager: ModelAssetManager
) {
    private val aiLogTag = "ClarityBoostAI"
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = "input"
    private val mutex = Mutex()"""
text = text.replace(old_class_head, new_class_head, 1)

# Restore GFPGAN weight 0.5 (authoritative parity requirement)
old_weight = """                val gfpganWeight = when {
                    eyeDistance <= 70.0 -> 0.65
                    eyeDistance >= 200.0 -> 0.50
                    else -> 0.65 - ((eyeDistance - 70.0) / (200.0 - 70.0)) * (0.65 - 0.50)
                }"""

new_weight = """                // Authoritative Python reference & project governance parity: constant 0.5 blend weight
                val gfpganWeight = 0.5"""
text = text.replace(old_weight, new_weight, 1)

# Update face alignment warpAffine to BORDER_REFLECT
old_align_warp = """                val alignedFace = Mat()
                Imgproc.warpAffine(currentMat, alignedFace, affineMatrix, Size(512.0, 512.0))"""

new_align_warp = """                val alignedFace = Mat()
                // Python reference: cv2.warpAffine(..., flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT)
                Imgproc.warpAffine(currentMat, alignedFace, affineMatrix, Size(512.0, 512.0), Imgproc.INTER_LINEAR, Core.BORDER_REFLECT)"""
text = text.replace(old_align_warp, new_align_warp, 1)

# Update inverse warps to BORDER_CONSTANT
old_inv_warp = """                        inverseWarped = Mat()
                        Imgproc.warpAffine(restoredFaceBlendedBgr, inverseWarped, inverseMatrix, currentMat.size())"""

new_inv_warp = """                        inverseWarped = Mat()
                        Imgproc.warpAffine(restoredFaceBlendedBgr, inverseWarped, inverseMatrix, currentMat.size(), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT)"""
text = text.replace(old_inv_warp, new_inv_warp, 1)

old_mask_warp = """                        maskWarped = Mat()
                        Imgproc.warpAffine(mask, maskWarped, inverseMatrix, currentMat.size())"""

new_mask_warp = """                        maskWarped = Mat()
                        Imgproc.warpAffine(mask, maskWarped, inverseMatrix, currentMat.size(), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT)"""
text = text.replace(old_mask_warp, new_mask_warp, 1)

# Wrap restoreFaces in mutex.withLock
old_restore_fun = """    suspend fun restoreFaces(
        bitmap: Bitmap,
        onFaceProgress: ((currentFace: Int, totalFaces: Int, elapsedFaceMs: Long) -> Unit)? = null
    ): Bitmap? {"""

new_restore_fun = """    suspend fun restoreFaces(
        bitmap: Bitmap,
        onFaceProgress: ((currentFace: Int, totalFaces: Int, elapsedFaceMs: Long) -> Unit)? = null
    ): Bitmap? = mutex.withLock {"""
text = text.replace(old_restore_fun, new_restore_fun, 1)

# Add closing brace for mutex.withLock before release()
old_end = """        Log.i(aiLogTag, "GFPGAN restored face count=$restoredFaceCount")
        originalMat.release()
        currentMat.release()
        return finalBitmap
    }

    fun release() {"""

new_end = """        Log.i(aiLogTag, "GFPGAN restored face count=$restoredFaceCount")
        originalMat.release()
        currentMat.release()
        return@withLock finalBitmap
    }

    fun release() {"""
text = text.replace(old_end, new_end, 1)

with open(face_path, "w", encoding="utf-8") as f:
    f.write(text)

print("OrtFaceRestorer updated with parity weight 0.5, BORDER_REFLECT, and Mutex")
