import re

# 1. Update OrtFaceRestorer
with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "r") as f:
    face_code = f.read()

# Load from file instead of bytes to save RAM
face_init_old = """                val bytes = context.assets.open("models/gfpgan_v1.4.onnx").readBytes()
                val opts = OrtSession.SessionOptions()
                opts.addNnapi() // Use Android GPU/NPU if available
                session = env?.createSession(bytes, opts)"""

face_init_new = """                val modelFile = java.io.File(context.cacheDir, "gfpgan_v1.4.onnx")
                if (!modelFile.exists()) {
                    context.assets.open("models/gfpgan_v1.4.onnx").use { input ->
                        java.io.FileOutputStream(modelFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                val opts = OrtSession.SessionOptions()
                try {
                    opts.addNnapi() // Use Android GPU/NPU if available
                } catch(e: Exception) {
                    Log.w("OrtFaceRestorer", "NNAPI not available, falling back to CPU")
                }
                session = env?.createSession(modelFile.absolutePath, opts)"""
face_code = face_code.replace(face_init_old, face_init_new)

# Close detector
face_detector_old = """        if (faces.isEmpty()) return bitmap"""
face_detector_new = """        detector.close()
        if (faces.isEmpty()) return bitmap"""
face_code = face_code.replace(face_detector_old, face_detector_new)

with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "w") as f:
    f.write(face_code)


# 2. Update OrtUpscaler
with open("app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt", "r") as f:
    upscale_code = f.read()

upscale_init_old = """                val bytes = context.assets.open("models/realesrgan_x4.onnx").readBytes()
                val opts = OrtSession.SessionOptions()
                opts.addNnapi() // Use Android GPU/NPU if available
                session = env?.createSession(bytes, opts)"""

upscale_init_new = """                val modelFile = java.io.File(context.cacheDir, "realesrgan_x4.onnx")
                if (!modelFile.exists()) {
                    context.assets.open("models/realesrgan_x4.onnx").use { input ->
                        java.io.FileOutputStream(modelFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                val opts = OrtSession.SessionOptions()
                try {
                    opts.addNnapi() // Use Android GPU/NPU if available
                } catch(e: Exception) {
                    Log.w("OrtUpscaler", "NNAPI not available, falling back to CPU")
                }
                session = env?.createSession(modelFile.absolutePath, opts)"""
upscale_code = upscale_code.replace(upscale_init_old, upscale_init_new)

with open("app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt", "w") as f:
    f.write(upscale_code)


# 3. Update LocalImageEnhancer
with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    enhancer_code = f.read()

# Make autoEnhance suspend
enhancer_code = enhancer_code.replace("private fun autoEnhance", "private suspend fun autoEnhance")

# Make faceEnhance suspend and remove runBlocking
enhancer_code = enhancer_code.replace("private fun faceEnhance", "private suspend fun faceEnhance")

face_logic_old = """        val restored = kotlinx.coroutines.runBlocking {
            ortFaceRestorer.restoreFaces(autoEnhanced)
        }"""
face_logic_new = """        val restored = ortFaceRestorer.restoreFaces(autoEnhanced)"""
enhancer_code = enhancer_code.replace(face_logic_old, face_logic_new)

# Some helper functions like denoiseEnhance, colorizeEnhance, etc. might call autoEnhance.
# We need to make them suspend too.
enhancer_code = enhancer_code.replace("private fun upscaleEnhance", "private suspend fun upscaleEnhance")
enhancer_code = enhancer_code.replace("private fun sharpenEnhance", "private suspend fun sharpenEnhance")
enhancer_code = enhancer_code.replace("private fun denoiseEnhance", "private suspend fun denoiseEnhance")
enhancer_code = enhancer_code.replace("private fun lowLightEnhance", "private suspend fun lowLightEnhance")
enhancer_code = enhancer_code.replace("private fun colorizeEnhance", "private suspend fun colorizeEnhance")

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "w") as f:
    f.write(enhancer_code)

print("Stability patches applied.")
