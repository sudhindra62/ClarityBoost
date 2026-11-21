import os

face_path = '/app/applet/app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt'
with open(face_path, 'r') as f:
    face_code = f.read()

target_face = """                    // Reconstruct data file from parts
                    java.io.FileOutputStream(dataFile).use { output ->
                        val parts = listOf("aa", "ab", "ac", "ad", "ae", "af", "ag", "ah")
                        for (part in parts) {
                            try {
                                context.assets.open("models/gfpgan_v1.4_deterministic.onnx.data.part$part").use { input ->
                                    val buffer = ByteArray(8192)
                                    var read: Int
                                    while (input.read(buffer).also { read = it } != -1) {
                                        output.write(buffer, 0, read)
                                    }
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("OrtFaceRestorer", "Error reading part $part: ${e.message}")
                            }
                        }
                    }"""

replace_face = """                    // Copy data file
                    context.assets.open("models/gfpgan_v1.4_deterministic.onnx.data").use { input ->
                        java.io.FileOutputStream(dataFile).use { output ->
                            input.copyTo(output)
                        }
                    }"""

if target_face in face_code:
    face_code = face_code.replace(target_face, replace_face)
    with open(face_path, 'w') as f:
        f.write(face_code)
    print("OrtFaceRestorer updated.")
else:
    print("Target face not found.")

up_path = '/app/applet/app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt'
with open(up_path, 'r') as f:
    up_code = f.read()

target_up = """                    java.io.FileOutputStream(dataFile).use { output ->
                        val parts = listOf("aa", "ab")
                        for (part in parts) {
                            try {
                                context.assets.open("models/realesrgan_x4.onnx.data.part$part").use { input ->
                                    val buffer = ByteArray(8192)
                                    var read: Int
                                    while (input.read(buffer).also { read = it } != -1) {
                                        output.write(buffer, 0, read)
                                    }
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("OrtUpscaler", "Error reading part $part: ${e.message}")
                            }
                        }
                    }"""

replace_up = """                    // Copy data file
                    context.assets.open("models/realesrgan_x4.onnx.data").use { input ->
                        java.io.FileOutputStream(dataFile).use { output ->
                            input.copyTo(output)
                        }
                    }"""

if target_up in up_code:
    up_code = up_code.replace(target_up, replace_up)
    with open(up_path, 'w') as f:
        f.write(up_code)
    print("OrtUpscaler updated.")
else:
    print("Target up not found.")
