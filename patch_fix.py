import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# Fix 1 in autoEnhance
old_auto = """                        faceMat.release()
                    }
                }
            }
                // ADD: Eye clarity enhancement — most noticeable portrait improvement
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }
            // Step 10"""
new_auto = """                        faceMat.release()
                    }
                }
                
                // ADD: Eye clarity enhancement — most noticeable portrait improvement
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }
            // Step 10"""
content = content.replace(old_auto, new_auto)


# Fix 2 in faceEnhance
old_face = """                    faceMat.release()
                }
            }
            if (analysis.faceRegions.isNotEmpty()) {
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }
            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)"""
            
# actually, let's look at exactly what I replaced in faceEnhance
# The original was:
#                    faceMat.release()
#                }
#            }
#            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)

# And I replaced with:
# \1
#            if (analysis.faceRegions.isNotEmpty()) {
#                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
#                mat.release()
#                mat = eyeEnhancedMat
#            }\2

# That should be fine, because \1 has `} }`, and \2 has `val temp...`
# wait, my regex was (faceMat\.release\(\)\s*\}\s*\})
# That matches `faceMat.release() \n } \n }`. Which is exactly two closing braces.
# So I output `faceMat.release() \n } \n }` then my `if` block, which has its own `{` and `}`.
# This should be balanced. Let's see if there is any extra bracket.
