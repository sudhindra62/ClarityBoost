import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'r') as f:
    content = f.read()

content = content.replace('    data class Error(val errorType: String, val errorMessage: String) : AnalyticsEvent()\n}', '')
content = content.replace('    data class LocalEnhancementStarted', '    data class Error(val errorType: String, val errorMessage: String) : AnalyticsEvent()\n    data class LocalEnhancementStarted')
content = content.replace('    data class FfmpegEncoderFallback(val from: String, val to: String) : AnalyticsEvent()\n}\n    data class Error(val errorType: String, val errorMessage: String) : AnalyticsEvent()\n}', '    data class FfmpegEncoderFallback(val from: String, val to: String) : AnalyticsEvent()\n}')
content = content.replace('}\n    data class Error', '    data class Error')

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'w') as f:
    f.write(content)
