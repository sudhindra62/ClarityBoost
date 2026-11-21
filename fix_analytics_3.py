import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'r') as f:
    content = f.read()

# I want to find the LAST occurrence of `FfmpegEncoderFallback`
# Actually, the file has duplicated stuff, but wait, look at line 323: `data class FfmpegEncoderFallback`
# I can just split by that and take everything before it (plus it).
idx = content.find("data class FfmpegEncoderFallback(val from: String, val to: String) : AnalyticsEvent()")

if idx != -1:
    clean_content = content[:idx] + "data class FfmpegEncoderFallback(val from: String, val to: String) : AnalyticsEvent()\n\n"
    clean_content += """    data class DeviceTierSelected(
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
}
"""
    with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'w') as f:
        f.write(clean_content)

