import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'r') as f:
    content = f.read()

# First we need to get rid of all the duplicate data class injections.
# We'll extract everything up to `data class TfliteGpuFallback(val reason: String) : AnalyticsEvent()` and `FfmpegEncoderFallback`
match = re.search(r'(package com\.clarityboost\.app\.analytics.*?data class FfmpegEncoderFallback\(val from: String, val to: String\) : AnalyticsEvent\(\))', content, re.DOTALL)
if match:
    clean_content = match.group(1) + """

    data class DeviceTierSelected(
        val tier: String,
        val tierLabel: String,
        val ramGb: Float,
        val cpuCores: Int,
        val thermalState: String,
        val batteryPercent: Int,
        val hasGpu: Boolean
    ) : AnalyticsEvent()

    data class ProcessingCompleted(
        val enhancementType: String,
        val fileType: String,
        val processingTimeMs: Long,
        val selectedTier: String,
        val thermalStateAtStart: String,
        val inputMegapixels: Float
    ) : AnalyticsEvent()

    data class ThermalThrottleOccurred(
        val originalTier: String,
        val downgradedToTier: String,
        val thermalState: String
    ) : AnalyticsEvent()

    object ThermalThrottleCount : AnalyticsEvent()
}"""
    
    with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'w') as f:
        f.write(clean_content)

