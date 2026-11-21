import re

with open("app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt", "r") as f:
    code = f.read()

bad = """                val inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, actualTileH.toLong(), actualTileW.toLong()))
                
                try {
                    val result = session?.run(mapOf("input" to inputTensor))
                    val outputTensor = result?.get(0) as? OnnxTensor
                    val outFloatArray = outputTensor?.floatBuffer ?: continue

                    // Valid output tile processing
                    val outTileH = actualTileH * scale
                    val outTileW = actualTileW * scale

                    // Calculate valid region to paste to avoid boundary artifacts
                    val validStartY = if (startY == 0) 0 else (overlap / 2) * scale
                    val validStartX = if (startX == 0) 0 else (overlap / 2) * scale
                    val validEndY = if (endY == originalMat.rows()) outTileH else outTileH - (overlap / 2) * scale
                    val validEndX = if (endX == originalMat.cols()) outTileW else outTileW - (overlap / 2) * scale

                    for (ty in validStartY until validEndY) {
                        for (tx in validStartX until validEndX) {
                            val r = (outFloatArray.get(0 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                            val g = (outFloatArray.get(1 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                            val b = (outFloatArray.get(2 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                            
                            val globalY = startY * scale + ty
                            val globalX = startX * scale + tx
                            if (globalY < outHeight && globalX < outWidth) {
                                outputMat.put(globalY, globalX, r, g, b)
                            }
                        }
                    }

                    inputTensor.close()
                    outputTensor.close()
                    result.close()
                } catch (e: Exception) {
                    Log.e("OrtUpscaler", "Inference Failed on Tile", e)
                }
                tileMat.release()"""

good = """                var inputTensor: OnnxTensor? = null
                var result: ai.onnxruntime.OrtSession.Result? = null
                
                try {
                    inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, actualTileH.toLong(), actualTileW.toLong()))
                    result = session?.run(mapOf("input" to inputTensor))
                    val outputTensor = result?.get(0) as? OnnxTensor
                    val outFloatArray = outputTensor?.floatBuffer
                    
                    if (outFloatArray != null) {
                        // Valid output tile processing
                        val outTileH = actualTileH * scale
                        val outTileW = actualTileW * scale

                        // Calculate valid region to paste to avoid boundary artifacts
                        val validStartY = if (startY == 0) 0 else (overlap / 2) * scale
                        val validStartX = if (startX == 0) 0 else (overlap / 2) * scale
                        val validEndY = if (endY == originalMat.rows()) outTileH else outTileH - (overlap / 2) * scale
                        val validEndX = if (endX == originalMat.cols()) outTileW else outTileW - (overlap / 2) * scale

                        for (ty in validStartY until validEndY) {
                            for (tx in validStartX until validEndX) {
                                val r = (outFloatArray.get(0 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                                val g = (outFloatArray.get(1 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                                val b = (outFloatArray.get(2 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                                
                                val globalY = startY * scale + ty
                                val globalX = startX * scale + tx
                                if (globalY < outHeight && globalX < outWidth) {
                                    outputMat.put(globalY, globalX, r, g, b)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("OrtUpscaler", "Inference Failed on Tile", e)
                } finally {
                    inputTensor?.close()
                    result?.close()
                    tileMat.release()
                }"""

code = code.replace(bad, good)

# Make sure we import Result explicitly just in case. But we used full package name ai.onnxruntime.OrtSession.Result, so it should be fine.

# Also, memory leak check in OrtUpscaler upscale signature. It is a normal function, but wait, if it's called inside a coroutine, we should add ensureActive() check so it stops if cancelled.
# Let's import kotlinx.coroutines.ensureActive and coroutineContext.
good_loop = """        for (y in 0 until originalMat.rows() step step) {
            for (x in 0 until originalMat.cols() step step) {"""
good_loop_new = """        for (y in 0 until originalMat.rows() step step) {
            for (x in 0 until originalMat.cols() step step) {
                // To prevent ANRs and allow cancellation
                // kotlinx.coroutines.currentCoroutineContext().ensureActive() - Needs suspend modifier.
                // We will just do a fast yield checking if Thread is interrupted, or we just let it be since upscale might not be suspend.
                if (Thread.currentThread().isInterrupted) {
                    originalMat.release()
                    outputMat.release()
                    return null
                }"""
code = code.replace(good_loop, good_loop_new)

with open("app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt", "w") as f:
    f.write(code)

print("Upscaler memory leak patch applied")
