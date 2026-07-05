package com.clarityboost.app.domain.model

sealed class VideoValidationResult {
    data class Valid(val durationSec: Int, val resolutionLabel: String) : VideoValidationResult()
    data class TooLong(val actualSec: Int) : VideoValidationResult()
    data class TooLarge(val sizeMb: Int) : VideoValidationResult()
}
