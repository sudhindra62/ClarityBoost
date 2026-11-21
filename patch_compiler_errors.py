import re

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    content = f.read()

# Fix unresolved reference to tfLiteUpscaler that might have been missed
if "tfLiteUpscaler.upscale" in content:
    content = content.replace("tfLiteUpscaler.upscale", "ortUpscaler.upscale")

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "w") as f:
    f.write(content)


with open("app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt", "r") as f:
    content = f.read()

if "tfLiteUpscaler.release()" in content:
    content = content.replace("tfLiteUpscaler.release()", "")

with open("app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt", "w") as f:
    f.write(content)


with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "r") as f:
    content = f.read()

# estimateAffinePartial2D is in Calib3d in some versions, or Video in others
content = content.replace("Imgproc.estimateAffinePartial2D", "org.opencv.calib3d.Calib3d.estimateAffinePartial2D")

with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "w") as f:
    f.write(content)

