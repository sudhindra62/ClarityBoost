import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# 1. Add enhanceEyeClarity method
method = """
    private fun enhanceEyeClarity(mat: Mat, faceRegions: List<android.graphics.Rect>): Mat {
        if (faceRegions.isEmpty()) return mat
        val result = mat.clone()
        for (faceRect in faceRegions) {
            val eyeTop = faceRect.top + (faceRect.height() * 0.15).toInt()
            val eyeBottom = faceRect.top + (faceRect.height() * 0.50).toInt()
            val eyeLeft = faceRect.left + (faceRect.width() * 0.05).toInt()
            val eyeRight = faceRect.right - (faceRect.width() * 0.05).toInt()
            if (eyeTop >= eyeBottom || eyeLeft >= eyeRight) continue
            if (eyeTop < 0 || eyeLeft < 0 || eyeBottom > mat.rows() || eyeRight > mat.cols()) continue
            val eyeRegionRect = org.opencv.core.Rect(
                eyeLeft, eyeTop,
                eyeRight - eyeLeft,
                eyeBottom - eyeTop
            )
            val eyeMat = result.submat(eyeRegionRect)
            val enhancedEyes = Mat()
            Imgproc.bilateralFilter(eyeMat, enhancedEyes, 5, 20.0, 20.0)
            val blurred = Mat()
            Imgproc.GaussianBlur(enhancedEyes, blurred, Size(0.0, 0.0), 0.8)
            val diff = Mat()
            Core.subtract(enhancedEyes, blurred, diff)
            Core.addWeighted(enhancedEyes, 1.0, diff, 1.8, 0.0, enhancedEyes)
            val lChannel = Mat()
            val eyeLab = Mat()
            Imgproc.cvtColor(enhancedEyes, eyeLab, Imgproc.COLOR_RGB2Lab)
            val eyeChannels = ArrayList<Mat>()
            Core.split(eyeLab, eyeChannels)
            val clahe = Imgproc.createCLAHE(2.5, Size(4.0, 4.0))
            clahe.apply(eyeChannels[0], lChannel)
            eyeChannels[0] = lChannel
            Core.merge(eyeChannels, eyeLab)
            Imgproc.cvtColor(eyeLab, enhancedEyes, Imgproc.COLOR_Lab2RGB)
            Core.addWeighted(enhancedEyes, 0.80, eyeMat, 0.20, 0.0, eyeMat)
            enhancedEyes.release(); blurred.release(); diff.release()
            eyeLab.release(); eyeChannels.forEach { it.release() }
        }
        return result
    }
"""

if "private fun enhanceEyeClarity" not in content:
    # insert before the last brace. Let's find the class end.
    pos = content.rfind("}")
    if pos != -1:
        content = content[:pos] + method + content[pos:]

# 2. Patch autoEnhance
# Looking for:
#                        Core.addWeighted(smoothFace, 0.65, faceMat, 0.35, 0.0, faceMat)
#                        smoothFace.release()
#                        faceMat.release()
#                    }
#                }
#            }
auto_old = """                        Core.addWeighted(smoothFace, 0.65, faceMat, 0.35, 0.0, faceMat)
                        smoothFace.release()
                        faceMat.release()
                    }
                }
            }"""

auto_new = """                        Core.addWeighted(smoothFace, 0.65, faceMat, 0.35, 0.0, faceMat)
                        smoothFace.release()
                        faceMat.release()
                    }
                }
                // ADD: Eye clarity enhancement — most noticeable portrait improvement
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }"""
if auto_old in content:
    content = content.replace(auto_old, auto_new)


# 3. Patch faceEnhance
# Looking for:
#                    layers.highFreq.release()
#                    sharpEye.release()
#                    eyeMat.release()
#                    faceMat.release()
#                }
#            }
#            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)
face_old = """                    layers.highFreq.release()
                    sharpEye.release()
                    eyeMat.release()
                    faceMat.release()
                }
            }
            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)"""

face_new = """                    layers.highFreq.release()
                    sharpEye.release()
                    eyeMat.release()
                    faceMat.release()
                }
            }
            
            if (analysis.faceRegions.isNotEmpty()) {
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }
            
            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)"""
if face_old in content:
    content = content.replace(face_old, face_new)


with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
