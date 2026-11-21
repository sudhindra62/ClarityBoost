import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt', 'r') as f:
    content = f.read()

# OOM and strength adjustments
old_laplacian = """    fun laplacianPyramidEnhance(mat: Mat, levels: Int = 4, enhanceStrength: Float = 1.4f): Mat {
        val gaussianPyramid = mutableListOf<Mat>()
        val laplacianPyramid = mutableListOf<Mat>()
        val matFloat = Mat()
        var reconstructed: Mat = Mat()
        val result = Mat()

        try {
            mat.convertTo(matFloat, CvType.CV_32F)
            gaussianPyramid.add(matFloat.clone())

            // 1. Build Gaussian pyramid
            for (i in 1..levels) {"""

new_laplacian = """    fun laplacianPyramidEnhance(mat: Mat, levels: Int = 4, enhanceStrength: Float = 1.2f): Mat {
        val actualLevels = if (mat.total() * mat.elemSize() > 40_000_000) 3 else levels
        val gaussianPyramid = mutableListOf<Mat>()
        val laplacianPyramid = mutableListOf<Mat>()
        val matFloat = Mat()
        var reconstructed: Mat = Mat()
        val result = Mat()

        try {
            mat.convertTo(matFloat, CvType.CV_32F)
            gaussianPyramid.add(matFloat.clone())

            // 1. Build Gaussian pyramid
            for (i in 1..actualLevels) {"""

content = content.replace(old_laplacian, new_laplacian)
content = content.replace("for (i in 0 until levels) {", "for (i in 0 until actualLevels) {")
content = content.replace("for (i in levels - 1 downTo 0) {", "for (i in actualLevels - 1 downTo 0) {")
content = content.replace("reconstructed = gaussianPyramid[levels].clone()", "reconstructed = gaussianPyramid[actualLevels].clone()")


old_unsharp = "fun adaptiveUnsharpMask(mat: Mat, sigma: Double = 2.0, strength: Float = 1.4f, threshold: Int = 4): Mat"
new_unsharp = "fun adaptiveUnsharpMask(mat: Mat, sigma: Double = 2.0, strength: Float = 1.1f, threshold: Int = 8): Mat"
content = content.replace(old_unsharp, new_unsharp)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt', 'w') as f:
    f.write(content)
