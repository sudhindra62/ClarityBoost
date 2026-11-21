import re

with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "r") as f:
    code = f.read()

bad = """                val inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, 512, 512))
                
                try {
                    val result = session?.run(mapOf("input" to inputTensor))
                    val outputTensor = result?.get(0) as? OnnxTensor
                    val outFloatArray = outputTensor?.floatBuffer ?: continue

                    // Denormalize [-1, 1] to [0, 255] HWC
                    val restoredFace = Mat(512, 512, CvType.CV_8UC3)
                    for (y in 0 until 512) {
                        for (x in 0 until 512) {
                            val r = ((outFloatArray.get(0 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                            val g = ((outFloatArray.get(1 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                            val b = ((outFloatArray.get(2 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                            restoredFace.put(y, x, r, g, b)
                        }
                    }

                    val inverseMatrix = Mat()
                    Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)

                    val inverseWarped = Mat()
                    Imgproc.warpAffine(restoredFace, inverseWarped, inverseMatrix, currentMat.size())

                    // Create Mask for feathered blending
                    val mask = Mat(512, 512, CvType.CV_8UC1, Scalar(255.0))
                    // Black out the edges
                    Imgproc.rectangle(mask, Point(0.0, 0.0), Point(511.0, 511.0), Scalar(0.0), 30)
                    Imgproc.GaussianBlur(mask, mask, Size(51.0, 51.0), 0.0)
                    
                    val maskWarped = Mat()
                    Imgproc.warpAffine(mask, maskWarped, inverseMatrix, currentMat.size())
                    
                    // Blend
                    val blended = currentMat.clone()
                    for (y in 0 until currentMat.rows()) {
                        for (x in 0 until currentMat.cols()) {
                            val alpha = maskWarped.get(y, x)[0] / 255.0
                            if (alpha > 0.01) {
                                val orig = currentMat.get(y, x)
                                val rest = inverseWarped.get(y, x)
                                blended.put(y, x, 
                                    orig[0] * (1 - alpha) + rest[0] * alpha,
                                    orig[1] * (1 - alpha) + rest[1] * alpha,
                                    orig[2] * (1 - alpha) + rest[2] * alpha
                                )
                            }
                        }
                    }
                    
                    currentMat.release()
                    currentMat = blended
                    
                    inputTensor.close()
                    outputTensor.close()
                    result.close()
                    restoredFace.release()
                    alignedFace.release()
                    affineMatrix.release()
                    inverseMatrix.release()
                    inverseWarped.release()
                    mask.release()
                    maskWarped.release()
                    
                } catch (e: Exception) {
                    Log.e("OrtFaceRestorer", "Inference Failed", e)
                }"""

good = """                var inputTensor: OnnxTensor? = null
                var result: ai.onnxruntime.OrtSession.Result? = null
                var restoredFace: Mat? = null
                var inverseMatrix: Mat? = null
                var inverseWarped: Mat? = null
                var mask: Mat? = null
                var maskWarped: Mat? = null
                
                try {
                    inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, 512, 512))
                    result = session?.run(mapOf("input" to inputTensor))
                    val outputTensor = result?.get(0) as? OnnxTensor
                    val outFloatArray = outputTensor?.floatBuffer
                    
                    if (outFloatArray != null) {
                        // Denormalize [-1, 1] to [0, 255] HWC
                        restoredFace = Mat(512, 512, CvType.CV_8UC3)
                        for (y in 0 until 512) {
                            for (x in 0 until 512) {
                                val r = ((outFloatArray.get(0 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                                val g = ((outFloatArray.get(1 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                                val b = ((outFloatArray.get(2 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                                restoredFace.put(y, x, r, g, b)
                            }
                        }

                        inverseMatrix = Mat()
                        Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)

                        inverseWarped = Mat()
                        Imgproc.warpAffine(restoredFace, inverseWarped, inverseMatrix, currentMat.size())

                        // Create Mask for feathered blending
                        mask = Mat(512, 512, CvType.CV_8UC1, Scalar(255.0))
                        // Black out the edges
                        Imgproc.rectangle(mask, Point(0.0, 0.0), Point(511.0, 511.0), Scalar(0.0), 30)
                        Imgproc.GaussianBlur(mask, mask, Size(51.0, 51.0), 0.0)
                        
                        maskWarped = Mat()
                        Imgproc.warpAffine(mask, maskWarped, inverseMatrix, currentMat.size())
                        
                        // Blend
                        val blended = currentMat.clone()
                        for (y in 0 until currentMat.rows()) {
                            for (x in 0 until currentMat.cols()) {
                                val alpha = maskWarped.get(y, x)[0] / 255.0
                                if (alpha > 0.01) {
                                    val orig = currentMat.get(y, x)
                                    val rest = inverseWarped.get(y, x)
                                    blended.put(y, x, 
                                        orig[0] * (1 - alpha) + rest[0] * alpha,
                                        orig[1] * (1 - alpha) + rest[1] * alpha,
                                        orig[2] * (1 - alpha) + rest[2] * alpha
                                    )
                                }
                            }
                        }
                        
                        currentMat.release()
                        currentMat = blended
                    }
                } catch (e: Exception) {
                    Log.e("OrtFaceRestorer", "Inference Failed", e)
                } finally {
                    inputTensor?.close()
                    result?.close()
                    restoredFace?.release()
                    alignedFace.release()
                    affineMatrix.release()
                    inverseMatrix?.release()
                    inverseWarped?.release()
                    mask?.release()
                    maskWarped?.release()
                }"""

code = code.replace(bad, good)

# also add Thread.currentThread().isInterrupted check
good_loop = """        for (face in faces) {"""
good_loop_new = """        for (face in faces) {
            if (Thread.currentThread().isInterrupted) {
                originalMat.release()
                currentMat.release()
                return null
            }"""
code = code.replace(good_loop, good_loop_new)

with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "w") as f:
    f.write(code)

print("Face memory leak patch applied")
