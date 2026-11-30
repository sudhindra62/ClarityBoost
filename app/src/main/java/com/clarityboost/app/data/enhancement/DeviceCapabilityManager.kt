package com.clarityboost.app.data.enhancement

import com.clarityboost.app.analytics.AnalyticsEvent
import com.clarityboost.app.analytics.AnalyticsManager
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class DeviceTier { LOW_END, MID_RANGE, HIGH_END }

data class ProcessingProfile(
    val imageResolutionLimit: Int,
    val sharpenStrength: Float,
    val textureRecoveryStrength: Float,
    val frequencySeparationEnabled: Boolean,
    val laplacianLevels: Int,
    val useTemporalVideoFilters: Boolean,
    val useEyeEnhancement: Boolean,
    val useAdvancedToneMapping: Boolean,
    val maxVideoResolution: Int,
    val useParallelProcessing: Boolean,
    val maxThreads: Int,
    val tier: DeviceTier,
    val tierLabel: String // "Basic" / "Standard" / "Premium"
)

@Singleton
class DeviceCapabilityManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val analyticsManager: AnalyticsManager
) {

    // SECTION 1 — RAM detection:
    private fun getRamGb(): Float = try {
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)
        memInfo.totalMem / (1024f * 1024f * 1024f) // Convert bytes → GB
    } catch (e: Exception) {
        4f // Safe default: assume 4GB = MID_RANGE
    }

    private fun getRamScore(): Int {
        val gb = getRamGb()
        return when {
            gb >= 8f -> 3   // HIGH_END
            gb >= 4f -> 2   // MID_RANGE
            else -> 1        // LOW_END
        }
    }

    // SECTION 2 — CPU cores detection:
    private fun getCpuCores(): Int = try {
        Runtime.getRuntime().availableProcessors()
    } catch (e: Exception) { 4 } // Safe default: 4 cores = MID_RANGE

    private fun getCpuScore(): Int {
        val cores = getCpuCores()
        return when {
            cores > 8 -> 3
            cores >= 6 -> 2
            else -> 1
        }
    }

    // SECTION 3 — Android Performance Class detection (API 31+):
    private fun getPerformanceClassScore(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when (Build.VERSION.MEDIA_PERFORMANCE_CLASS) {
                Build.VERSION_CODES.S -> 2       // Performance class 12 = MID_RANGE
                Build.VERSION_CODES.TIRAMISU -> 3 // Performance class 13 = HIGH_END
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> 3 // Performance class 14 = HIGH_END
                else -> 0  // Unknown or below class 12
            }
        } else {
            0  // Pre-S: ignore performance class
        }
    }

    // SECTION 4 — Thermal state detection:
    enum class ThermalState { COOL, WARM, HOT, SEVERE, UNKNOWN }

    fun getThermalState(): ThermalState = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val headroom = powerManager.getThermalHeadroom(5)
            when {
                headroom < 0f -> ThermalState.UNKNOWN // Negative = no data = safe unknown
                headroom < 0.2f -> ThermalState.SEVERE
                headroom < 0.4f -> ThermalState.HOT
                headroom < 0.65f -> ThermalState.WARM
                else -> ThermalState.COOL
            }
        } else {
            ThermalState.UNKNOWN  // Pre-R: cannot measure, represent unknown safely
        }
    } catch (e: Exception) { ThermalState.UNKNOWN } // Safe default: represent unknown safely

    // SECTION 5 — Battery level detection:
    private fun getBatteryPercent(): Int = try {
        val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context.registerReceiver(null, intentFilter)
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) ((level.toFloat() / scale.toFloat()) * 100).toInt() else 100
    } catch (e: Exception) { 100 } // Safe default: assume full battery

    // SECTION 6 — OpenGL ES graphics capability check (note: ONNX inference uses CPU execution):
    private fun hasOpenGlEs31(): Boolean = try {
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val configInfo = actManager.deviceConfigurationInfo
        // OpenGL ES 3.1+ is graphics capability only; ONNX Runtime runs on CPU threads
        configInfo.reqGlEsVersion >= 0x00030001
    } catch (e: Exception) { false }

    // SECTION 7 — Compute base tier from scores:
    private fun computeBaseTier(): DeviceTier {
        val ramScore = getRamScore()
        val cpuScore = getCpuScore()
        val perfClassScore = getPerformanceClassScore()
        val hasGles31 = hasOpenGlEs31()
        // Weighted composite score
        // RAM = most important (40%), CPU = (35%), PerfClass = (15%), GLES3.1 = (10%)
        val composite = (ramScore * 0.40 + cpuScore * 0.35 + perfClassScore * 0.15 + (if (hasGles31) 3 else 1) * 0.10)
        return when {
            composite >= 2.6 -> DeviceTier.HIGH_END
            composite >= 1.8 -> DeviceTier.MID_RANGE
            else -> DeviceTier.LOW_END
        }
    }

    // SECTION 8 — Apply thermal and battery adjustments:
    private fun applyAdjustments(baseTier: DeviceTier): DeviceTier {
        val thermal = getThermalState()
        val battery = getBatteryPercent()
        var tier = baseTier
        // Thermal downgrades
        tier = when (thermal) {
            ThermalState.SEVERE -> DeviceTier.LOW_END  // Force minimum
            ThermalState.HOT -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
            ThermalState.WARM -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE  // Only downgrade HIGH
                else -> tier  // Keep MID and LOW
            }
            ThermalState.COOL -> tier
            ThermalState.UNKNOWN -> if (tier == DeviceTier.HIGH_END) DeviceTier.MID_RANGE else tier // Conservative cap when thermal sensor unavailable
        }
        // Battery downgrade
        if (battery in 1..19) {
            tier = when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
        }

        if (tier != baseTier) {
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleOccurred(
                originalTier = baseTier.name,
                downgradedToTier = tier.name,
                thermalState = thermal.name
            ))
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleCount)
        }
        return tier
    }

    // SECTION 9 — Build ProcessingProfile from tier:
    private fun buildProfile(tier: DeviceTier): ProcessingProfile {
        val profile = when (tier) {
            DeviceTier.LOW_END -> ProcessingProfile(
                imageResolutionLimit = 1440,
                sharpenStrength = 0.9f,
                textureRecoveryStrength = 0.8f,
                frequencySeparationEnabled = false,
                laplacianLevels = 2,
                useTemporalVideoFilters = false,
                useEyeEnhancement = false,
                useAdvancedToneMapping = false,
                maxVideoResolution = 720,
                useParallelProcessing = false,
                maxThreads = 2,
                tier = DeviceTier.LOW_END,
                tierLabel = "Basic"
            )
            DeviceTier.MID_RANGE -> ProcessingProfile(
                imageResolutionLimit = 2048,
                sharpenStrength = 1.15f,
                textureRecoveryStrength = 1.0f,
                frequencySeparationEnabled = true,
                laplacianLevels = 3,
                useTemporalVideoFilters = true,
                useEyeEnhancement = true,
                useAdvancedToneMapping = true,
                maxVideoResolution = 1080,
                useParallelProcessing = true,
                maxThreads = 4,
                tier = DeviceTier.MID_RANGE,
                tierLabel = "Standard"
            )
            DeviceTier.HIGH_END -> ProcessingProfile(
                imageResolutionLimit = 4032,   // ~12MP longest side
                sharpenStrength = 1.3f,
                textureRecoveryStrength = 1.2f,
                frequencySeparationEnabled = true,
                laplacianLevels = 5,
                useTemporalVideoFilters = true,
                useEyeEnhancement = true,
                useAdvancedToneMapping = true,
                maxVideoResolution = 2160,     // 4K
                useParallelProcessing = true,
                maxThreads = Runtime.getRuntime().availableProcessors(),
                tier = DeviceTier.HIGH_END,
                tierLabel = "Premium"
            )
        }
        // Validate — ensure no value is outside safe bounds
        return profile.copy(
            maxThreads = profile.maxThreads.coerceIn(1, 8),
            laplacianLevels = profile.laplacianLevels.coerceIn(1, 6),
            sharpenStrength = profile.sharpenStrength.coerceIn(0.5f, 2.0f),
            textureRecoveryStrength = profile.textureRecoveryStrength.coerceIn(0.5f, 1.5f),
            imageResolutionLimit = profile.imageResolutionLimit.coerceIn(720, 4032)
        )
    }

    // SECTION 10 — Public API with caching:
    // Cache profile for current session — re-evaluate if thermal changes
    private var cachedProfile: ProcessingProfile? = null
    private var cacheTimestampMs: Long = 0L
    private val CACHE_VALIDITY_MS = 30_000L // Re-evaluate every 30 seconds
    fun getProfile(): ProcessingProfile {
        return try {
            val now = System.currentTimeMillis()
            if (cachedProfile == null || (now - cacheTimestampMs) > CACHE_VALIDITY_MS) {
                val baseTier = computeBaseTier()
                val adjustedTier = applyAdjustments(baseTier)
                cachedProfile = buildProfile(adjustedTier)
                cacheTimestampMs = now
            }
            cachedProfile!!
        } catch (e: Exception) {
            android.util.Log.e("DeviceCapabilityManager", "Profile detection failed — using MID_RANGE default", e)
            buildProfile(DeviceTier.MID_RANGE)
        }
    }
    fun getTierLabel(): String = getProfile().tierLabel
    fun getCurrentTier(): DeviceTier = getProfile().tier
    // Force re-evaluation (called when thermal state changes)
    fun invalidateCache() { cachedProfile = null }
    // Diagnostic info for analytics
    fun getDiagnostics(): Map<String, Any> = mapOf(
        "ram_gb" to getRamGb(),
        "cpu_cores" to getCpuCores(),
        "battery_percent" to getBatteryPercent(),
        "thermal_state" to getThermalState().name,
        "has_gles_3_1" to hasOpenGlEs31(),
        "onnx_execution_provider" to "CPU",
        "selected_tier" to getCurrentTier().name
    )

    fun getSafeThermalProfile(): ProcessingProfile {
        return buildProfile(DeviceTier.LOW_END).copy(
            imageResolutionLimit = 1080,
            useParallelProcessing = false,
            maxThreads = 1,
            frequencySeparationEnabled = false,
            laplacianLevels = 1,
            tierLabel = "Thermal-Safe"
        )
    }

    private var thermalThrottleCount = 0
    private var thermalExecutor: java.util.concurrent.ExecutorService? = null
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null

    fun getThermalThrottleCount(): Int = thermalThrottleCount

    @RequiresApi(Build.VERSION_CODES.R)
    @Synchronized
    fun registerThermalListener() {
        if (thermalListener != null) {
            android.util.Log.d("DeviceCapabilityManager", "Thermal listener already registered")
            return
        }
        var createdExecutor: java.util.concurrent.ExecutorService? = null
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
                Thread(r, "CB-ThermalMonitor").apply { isDaemon = true }
            }
            createdExecutor = executor
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                val newThermal = when (status) {
                    PowerManager.THERMAL_STATUS_SEVERE,
                    PowerManager.THERMAL_STATUS_CRITICAL,
                    PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalState.SEVERE
                    PowerManager.THERMAL_STATUS_MODERATE -> ThermalState.HOT
                    PowerManager.THERMAL_STATUS_LIGHT -> ThermalState.WARM
                    PowerManager.THERMAL_STATUS_NONE -> ThermalState.COOL
                    else -> ThermalState.UNKNOWN
                }
                if (newThermal == ThermalState.HOT || newThermal == ThermalState.SEVERE) {
                    thermalThrottleCount++
                    invalidateCache()
                    android.util.Log.i("DeviceCapabilityManager", "Thermal state changed to $newThermal — cache invalidated")
                }
            }
            powerManager.addThermalStatusListener(executor, listener)
            thermalExecutor = executor
            thermalListener = listener
            android.util.Log.i("DeviceCapabilityManager", "Thermal listener registered successfully")
        } catch (e: Exception) {
            createdExecutor?.shutdownNow()
            android.util.Log.e("DeviceCapabilityManager", "Thermal listener registration failed", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    @Synchronized
    fun unregisterThermalListener() {
        val listener = thermalListener ?: return
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            powerManager.removeThermalStatusListener(listener)
            android.util.Log.i("DeviceCapabilityManager", "Thermal listener unregistered successfully")
        } catch (e: Exception) {
            android.util.Log.e("DeviceCapabilityManager", "Thermal listener unregistration failed", e)
        } finally {
            thermalExecutor?.shutdownNow()
            thermalExecutor = null
            thermalListener = null
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun buildProfileForTest(tier: DeviceTier): ProcessingProfile = buildProfile(tier)

    @androidx.annotation.VisibleForTesting
    internal fun applyAdjustmentsForTest(
        baseTier: DeviceTier,
        thermalState: ThermalState,
        batteryPercent: Int
    ): DeviceTier {
        var tier = baseTier
        tier = when (thermalState) {
            ThermalState.SEVERE -> DeviceTier.LOW_END
            ThermalState.HOT -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
            ThermalState.WARM -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                else -> tier
            }
            ThermalState.COOL -> tier
            ThermalState.UNKNOWN -> if (tier == DeviceTier.HIGH_END) DeviceTier.MID_RANGE else tier
        }
        if (batteryPercent in 1..19) {
            tier = when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
        }
        return tier
    }

    @androidx.annotation.VisibleForTesting
    internal fun forceExpireCache() { cacheTimestampMs = 0L }
}
