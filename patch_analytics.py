import re

# 1. AnalyticsEvent.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'r') as f:
    content = f.read()

new_events = """
    data class DeviceTierSelected(
        val tier: String, // "LOW_END" / "MID_RANGE" / "HIGH_END"
        val tierLabel: String, // "Basic" / "Standard" / "Premium"
        val ramGb: Float,
        val cpuCores: Int,
        val thermalState: String,
        val batteryPercent: Int,
        val hasGpu: Boolean
    ) : AnalyticsEvent()

    data class ProcessingCompleted(
        val enhancementType: String,
        val fileType: String, // "image" / "video"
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

    object ThermalThrottleCount : AnalyticsEvent() // Increment counter event
}"""

content = content.replace("}", new_events)
with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'w') as f:
    f.write(content)

# 2. AnalyticsManager.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsManager.kt', 'r') as f:
    content = f.read()

new_when_events = """
            is AnalyticsEvent.DeviceTierSelected -> {
                bundle.putString("tier", event.tier)
                bundle.putString("tier_label", event.tierLabel)
                bundle.putFloat("ram_gb", event.ramGb)
                bundle.putInt("cpu_cores", event.cpuCores)
                bundle.putString("thermal_state", event.thermalState)
                bundle.putInt("battery_percent", event.batteryPercent)
                bundle.putBoolean("has_gpu", event.hasGpu)
                "device_tier_selected"
            }
            is AnalyticsEvent.ProcessingCompleted -> {
                bundle.putString("enhancement_type", event.enhancementType)
                bundle.putString("file_type", event.fileType)
                bundle.putLong("processing_time_ms", event.processingTimeMs)
                bundle.putString("selected_tier", event.selectedTier)
                bundle.putString("thermal_state", event.thermalStateAtStart)
                bundle.putFloat("input_megapixels", event.inputMegapixels)
                "processing_completed"
            }
            is AnalyticsEvent.ThermalThrottleOccurred -> {
                bundle.putString("original_tier", event.originalTier)
                bundle.putString("downgraded_to", event.downgradedToTier)
                bundle.putString("thermal_state", event.thermalState)
                "thermal_throttle"
            }
            is AnalyticsEvent.ThermalThrottleCount -> {
                "thermal_throttle_count"
            }
            else -> {"""

content = content.replace("            else -> {", new_when_events)
with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsManager.kt', 'w') as f:
    f.write(content)

# 3. ImageEnhancementWorker.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt', 'r') as f:
    content = f.read()

import_manager = "import com.clarityboost.app.analytics.AnalyticsEvent\nimport com.clarityboost.app.analytics.AnalyticsManager\nimport com.clarityboost.app.data.enhancement.DeviceCapabilityManager\nimport android.graphics.BitmapFactory\n"
content = content.replace("import com.clarityboost.app.pipeline.LocalProcessingPipeline\n", import_manager + "import com.clarityboost.app.pipeline.LocalProcessingPipeline\n")

old_constructor = """class ImageEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localImageEnhancer: LocalImageEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder
)"""
new_constructor = """class ImageEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localImageEnhancer: LocalImageEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder,
    private val deviceCapabilityManager: DeviceCapabilityManager,
    private val analyticsManager: AnalyticsManager
)"""
content = content.replace(old_constructor, new_constructor)

old_logic = """        setProgress(workDataOf("progress" to 10, "stage" to "Analyzing scene..."))
        
        val result = localImageEnhancer.enhance(inputUri, enhancementType, jobId)
        setProgress(workDataOf("progress" to 80, "stage" to "Saving to gallery..."))
        
        return@withContext result.fold(
            onSuccess = { outputFile ->
                localProcessingPipeline.onImageComplete(jobId, outputFile)
                setProgress(workDataOf("progress" to 100, "stage" to "Done!"))
                Result.success(workDataOf("jobId" to jobId, "localPath" to outputFile.absolutePath))
            },"""
new_logic = """        setProgress(workDataOf("progress" to 10, "stage" to "Analyzing scene..."))
        
        val profile = deviceCapabilityManager.getProfile()
        val diagnostics = deviceCapabilityManager.getDiagnostics()
        // Fire tier selected event
        analyticsManager.logEvent(AnalyticsEvent.DeviceTierSelected(
            tier = profile.tier.name,
            tierLabel = profile.tierLabel,
            ramGb = diagnostics["ram_gb"] as Float,
            cpuCores = diagnostics["cpu_cores"] as Int,
            thermalState = diagnostics["thermal_state"] as String,
            batteryPercent = diagnostics["battery_percent"] as Int,
            hasGpu = diagnostics["has_gpu"] as Boolean
        ))
        val startTime = System.currentTimeMillis()
        
        val result = localImageEnhancer.enhance(inputUri, enhancementType, jobId)
        setProgress(workDataOf("progress" to 80, "stage" to "Saving to gallery..."))
        
        return@withContext result.fold(
            onSuccess = { outputFile ->
                val durationMs = System.currentTimeMillis() - startTime
                
                // Get image dimensions for inputMegapixels
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                applicationContext.contentResolver.openInputStream(inputUri)?.use { 
                    BitmapFactory.decodeStream(it, null, options) 
                }
                
                analyticsManager.logEvent(AnalyticsEvent.ProcessingCompleted(
                    enhancementType = enhancementType.name,
                    fileType = "image",
                    processingTimeMs = durationMs,
                    selectedTier = profile.tierLabel,
                    thermalStateAtStart = diagnostics["thermal_state"] as String,
                    inputMegapixels = (options.outWidth * options.outHeight / 1_000_000f)
                ))
                
                localProcessingPipeline.onImageComplete(jobId, outputFile)
                setProgress(workDataOf("progress" to 100, "stage" to "Done!"))
                Result.success(workDataOf("jobId" to jobId, "localPath" to outputFile.absolutePath))
            },"""
content = content.replace(old_logic, new_logic)
with open('/app/applet/app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt', 'w') as f:
    f.write(content)

# 4. DeviceCapabilityManager.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt', 'r') as f:
    content = f.read()

import_man = "import com.clarityboost.app.analytics.AnalyticsEvent\nimport com.clarityboost.app.analytics.AnalyticsManager\n"
content = content.replace("import android.app.ActivityManager\n", import_man + "import android.app.ActivityManager\n")

content = content.replace("class DeviceCapabilityManager @Inject constructor(\n    @ApplicationContext private val context: Context\n)", "class DeviceCapabilityManager @Inject constructor(\n    @ApplicationContext private val context: Context,\n    private val analyticsManager: AnalyticsManager\n)")

old_apply = """        // Thermal downgrades
        tier = when (thermal) {
            ThermalState.SEVERE -> DeviceTier.LOW_END  // Force minimum
            ThermalState.HOT -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
            else -> tier
        }
        
        // Battery downgrades
        if (battery < 15 && tier == DeviceTier.HIGH_END) {
            tier = DeviceTier.MID_RANGE
        }
        
        return tier"""

new_apply = """        // Thermal downgrades
        tier = when (thermal) {
            ThermalState.SEVERE -> DeviceTier.LOW_END  // Force minimum
            ThermalState.HOT -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
            else -> tier
        }
        
        // Battery downgrades
        if (battery < 15 && tier == DeviceTier.HIGH_END) {
            tier = DeviceTier.MID_RANGE
        }
        
        if (tier != baseTier) {
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleOccurred(
                originalTier = baseTier.name,
                downgradedToTier = tier.name,
                thermalState = thermal.name
            ))
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleCount)
        }
        
        return tier"""
content = content.replace(old_apply, new_apply)
with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt', 'w') as f:
    f.write(content)

