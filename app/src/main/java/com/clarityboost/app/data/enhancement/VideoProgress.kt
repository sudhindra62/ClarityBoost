package com.clarityboost.app.data.enhancement

import java.io.File

sealed class VideoProgress {
    data class Processing(val percent: Int, val message: String) : VideoProgress()
    data class Complete(val outputFile: File) : VideoProgress()
    data class Failed(val error: String) : VideoProgress()
}
