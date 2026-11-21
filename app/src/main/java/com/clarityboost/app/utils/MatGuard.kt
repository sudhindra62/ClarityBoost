package com.clarityboost.app.utils

import org.opencv.core.Mat

inline fun <T> withMat(block: (Mat) -> T): T {
    val mat = Mat()
    return try {
        block(mat)
    } finally {
        mat.release()
    }
}
