package com.clarityboost.app.ai.landmarks

import android.graphics.PointF
import org.opencv.core.Point

/**
 * 3D Landmark representation with normalized coordinates [0.0..1.0].
 * Z represents estimated relative depth (positive points towards screen/camera).
 */
data class LandmarkPoint3D(
    val x: Float,
    val y: Float,
    val z: Float = 0.0f
) {
    fun toPixelPointF(imageWidth: Int, imageHeight: Int): PointF {
        return PointF(x * imageWidth, y * imageHeight)
    }

    fun toOpenCvPoint(imageWidth: Int, imageHeight: Int): Point {
        return Point((x * imageWidth).toDouble(), (y * imageHeight).toDouble())
    }
}

/**
 * Explicit capability and fidelity state for facial landmark topologies.
 * Enforces architectural truthfulness: contour models must never masquerade as dense meshes.
 */
enum class LandmarkCapability {
    AUTHENTIC_478_DENSE_MESH, // Measured 478 dense 3D points from MediaPipe Tasks Vision
    MLKIT_AUTHENTIC_CONTOURS,  // Discrete measured contours from Google ML Kit (oval, eyes, lips)
    SYNTHETIC_TEST_MESH,       // Explicitly flagged unit-test-only synthetic mesh
    UNAVAILABLE                // Landmark detection failed, uninitialized, or rejected
}

/**
 * Facial landmark tracking result.
 * Supports both dense 478-point MediaPipe meshes and truthful ML Kit contour representations.
 */
data class FaceMeshResult(
    val landmarks: List<LandmarkPoint3D> = emptyList(),
    val confidence: Float = 1.0f,
    val capability: LandmarkCapability = LandmarkCapability.AUTHENTIC_478_DENSE_MESH,
    val authenticFaceOval: List<LandmarkPoint3D> = emptyList(),
    val authenticLeftEyeContour: List<LandmarkPoint3D> = emptyList(),
    val authenticRightEyeContour: List<LandmarkPoint3D> = emptyList(),
    val authenticInnerLipContour: List<LandmarkPoint3D> = emptyList(),
    val authenticOuterLipContour: List<LandmarkPoint3D> = emptyList(),
    val authenticLeftIrisCenter: LandmarkPoint3D? = null,
    val authenticRightIrisCenter: LandmarkPoint3D? = null,
    val authenticLeftIrisBoundary: List<LandmarkPoint3D> = emptyList(),
    val authenticRightIrisBoundary: List<LandmarkPoint3D> = emptyList()
) {
    init {
        if (capability == LandmarkCapability.AUTHENTIC_478_DENSE_MESH) {
            require(landmarks.size == 478 || landmarks.isEmpty()) {
                "FaceMeshResult requires exactly 478 landmarks (or empty for fallback), got: ${landmarks.size}"
            }
        }
    }

    val isValid: Boolean get() = when (capability) {
        LandmarkCapability.AUTHENTIC_478_DENSE_MESH -> landmarks.size == 478
        LandmarkCapability.MLKIT_AUTHENTIC_CONTOURS -> authenticFaceOval.isNotEmpty() && authenticLeftEyeContour.isNotEmpty() && authenticRightEyeContour.isNotEmpty()
        LandmarkCapability.SYNTHETIC_TEST_MESH -> landmarks.size == 478
        LandmarkCapability.UNAVAILABLE -> false
    }

    val isDenseMesh: Boolean get() = (capability == LandmarkCapability.AUTHENTIC_478_DENSE_MESH || capability == LandmarkCapability.SYNTHETIC_TEST_MESH) && landmarks.size == 478
    val hasAuthenticIris: Boolean get() = (isDenseMesh) || (authenticLeftIrisCenter != null && authenticRightIrisCenter != null)
    val hasAuthenticTeethBoundary: Boolean get() = (isDenseMesh) || authenticInnerLipContour.isNotEmpty()

    /**
     * Canonical MediaPipe Landmark Indices for Eye and Iris Structures:
     */
    companion object {
        // Left Eye Eyelid Contour (16 points)
        val LEFT_EYE_CONTOUR_INDICES = listOf(
            362, 382, 381, 380, 374, 373, 390, 249, 263, 466, 388, 387, 386, 385, 384, 398
        )

        // Left Iris (Center: 473, Boundary: 474, 475, 476, 477)
        const val LEFT_IRIS_CENTER_INDEX = 473
        val LEFT_IRIS_BOUNDARY_INDICES = listOf(474, 475, 476, 477)
        val LEFT_IRIS_FULL_INDICES = listOf(473, 474, 475, 476, 477)

        // Right Eye Eyelid Contour (16 points)
        val RIGHT_EYE_CONTOUR_INDICES = listOf(
            33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246
        )

        // Right Iris (Center: 468, Boundary: 469, 470, 471, 472)
        const val RIGHT_IRIS_CENTER_INDEX = 468
        val RIGHT_IRIS_BOUNDARY_INDICES = listOf(469, 470, 471, 472)
        val RIGHT_IRIS_FULL_INDICES = listOf(468, 469, 470, 471, 472)

        // Inner Lip Contour (Encloses exposed teeth/mouth cavity)
        val INNER_LIP_INDICES = listOf(
            78, 191, 80, 81, 82, 13, 312, 311, 310, 415, 308,
            324, 318, 402, 317, 14, 87, 178, 88, 95
        )

        // Outer Lip Contour
        val OUTER_LIP_INDICES = listOf(
            61, 185, 40, 39, 37, 0, 267, 269, 270, 409, 291,
            375, 321, 405, 314, 17, 84, 181, 91, 146
        )

        // Face Oval (Silhouette boundary)
        val FACE_OVAL_INDICES = listOf(
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109
        )
    }

    fun getLeftEyeContour(): List<LandmarkPoint3D> {
        return if (isDenseMesh) getSubset(LEFT_EYE_CONTOUR_INDICES) else authenticLeftEyeContour
    }

    fun getLeftIrisPoints(): List<LandmarkPoint3D> {
        return if (isDenseMesh) {
            getSubset(LEFT_IRIS_FULL_INDICES)
        } else if (authenticLeftIrisCenter != null && authenticLeftIrisBoundary.isNotEmpty()) {
            listOf(authenticLeftIrisCenter) + authenticLeftIrisBoundary
        } else if (authenticLeftIrisCenter != null) {
            listOf(authenticLeftIrisCenter)
        } else {
            emptyList()
        }
    }

    fun getLeftIrisCenter(): LandmarkPoint3D? {
        return if (isDenseMesh) landmarks.getOrNull(LEFT_IRIS_CENTER_INDEX) else authenticLeftIrisCenter
    }

    fun getRightEyeContour(): List<LandmarkPoint3D> {
        return if (isDenseMesh) getSubset(RIGHT_EYE_CONTOUR_INDICES) else authenticRightEyeContour
    }

    fun getRightIrisPoints(): List<LandmarkPoint3D> {
        return if (isDenseMesh) {
            getSubset(RIGHT_IRIS_FULL_INDICES)
        } else if (authenticRightIrisCenter != null && authenticRightIrisBoundary.isNotEmpty()) {
            listOf(authenticRightIrisCenter) + authenticRightIrisBoundary
        } else if (authenticRightIrisCenter != null) {
            listOf(authenticRightIrisCenter)
        } else {
            emptyList()
        }
    }

    fun getRightIrisCenter(): LandmarkPoint3D? {
        return if (isDenseMesh) landmarks.getOrNull(RIGHT_IRIS_CENTER_INDEX) else authenticRightIrisCenter
    }

    fun getInnerLipContour(): List<LandmarkPoint3D> {
        return if (isDenseMesh) getSubset(INNER_LIP_INDICES) else authenticInnerLipContour
    }

    fun getOuterLipContour(): List<LandmarkPoint3D> {
        return if (isDenseMesh) getSubset(OUTER_LIP_INDICES) else authenticOuterLipContour
    }

    fun getFaceOval(): List<LandmarkPoint3D> {
        return if (isDenseMesh) getSubset(FACE_OVAL_INDICES) else authenticFaceOval
    }

    private fun getSubset(indices: List<Int>): List<LandmarkPoint3D> {
        if (!isDenseMesh) return emptyList()
        return indices.mapNotNull { idx -> landmarks.getOrNull(idx) }
    }
}
