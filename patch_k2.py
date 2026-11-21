import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# 1. autoEnhance
# Replace:
#                        faceMat.release()
#                    }
#                }
#            }
#            // Step 10
auto_pattern = r"(faceMat\.release\(\)\s*\}\s*\}\s*\})(\s*// Step 10)"
auto_replacement = r"""\1
                // ADD: Eye clarity enhancement — most noticeable portrait improvement
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }\2"""
content = re.sub(auto_pattern, auto_replacement, content)

# 2. faceEnhance
# Replace:
#                    faceMat.release()
#                }
#            }
#            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)
face_pattern = r"(faceMat\.release\(\)\s*\}\s*\})(\s*val temp = EnhancementAlgorithms\.applyColorProfile)"
face_replacement = r"""\1
            if (analysis.faceRegions.isNotEmpty()) {
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }\2"""
content = re.sub(face_pattern, face_replacement, content)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
