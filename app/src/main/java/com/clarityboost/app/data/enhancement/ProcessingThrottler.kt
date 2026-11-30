package com.clarityboost.app.data.enhancement

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.clarityboost.app.utils.BitmapMemoryManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProcessingThrottler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "ProcessingThrottler"
        const val CACHE_TTL_MS = 2000L
        const val DEFAULT_MAX_WAIT_MS = 30000L
        const val DEFAULT_CHECK_INTERVAL_MS = 1500L

        // Default Android ADPF / Thermal envelope thresholds relative to severe throttling threshold 1.0
        const val HEADROOM_WARM_THRESHOLD = 0.75f
        const val HEADROOM_HOT_THRESHOLD = 0.88f
        const val HEADROOM_SEVERE_THRESHOLD = 1.00f
    }

    enum class ThermalStatus { COOL, WARM, HOT, CRITICAL, UNKNOWN }

    // Test seams for deterministic unit testing without hardware dependencies
    internal var powerManagerProvider: (() -> PowerManager?)? = null
    internal var thermalHeadroomProvider: ((Int) -> Float)? = null
    internal var currentThermalStatusProvider: (() -> Int)? = null
    internal var timeProvider: () -> Long = { System.currentTimeMillis() }
    internal var availableRamProvider: (() -> Long)? = null
    internal var availableProcessorsProvider: () -> Int = { Runtime.getRuntime().availableProcessors() }
    internal var apiLevelProvider: () -> Int = { Build.VERSION.SDK_INT }

    @Volatile
    private var cachedStatus: ThermalStatus = ThermalStatus.UNKNOWN
    @Volatile
    private var lastSampleTimeMs: Long = 0L

    private fun getPowerManager(): PowerManager? {
        return powerManagerProvider?.invoke()
            ?: (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
    }

    /**
     * Samples the current device thermal status with rate-limiting cache.
     *
     * Lower thermal headroom indicates lower thermal envelope consumption (cooler device).
     * 0.0 = completely cool, 1.0 = severe throttling threshold, >1.0 = actively throttling.
     */
    @SuppressLint("NewApi")
    fun getThermalStatus(forceRefresh: Boolean = false): ThermalStatus {
        val now = timeProvider()
        if (!forceRefresh && (now - lastSampleTimeMs) < CACHE_TTL_MS && cachedStatus != ThermalStatus.UNKNOWN) {
            return cachedStatus
        }

        val powerManager = getPowerManager()
        if (powerManager == null) {
            cachedStatus = ThermalStatus.UNKNOWN
            lastSampleTimeMs = now
            return ThermalStatus.UNKNOWN
        }

        val apiLevel = apiLevelProvider()

        val isRealEmulatorVirtualHal = thermalHeadroomProvider == null &&
            currentThermalStatusProvider == null &&
            (Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
                Build.PRODUCT.contains("sdk_gphone", ignoreCase = true) ||
                Build.FINGERPRINT.contains("generic", ignoreCase = true))

        // 1. API 30+ (Android R): Thermal Headroom
        if (apiLevel >= Build.VERSION_CODES.R && !isRealEmulatorVirtualHal) {
            try {
                val headroom = thermalHeadroomProvider?.invoke(5) ?: powerManager.getThermalHeadroom(5)
                if (!headroom.isNaN() && headroom >= 0.0f) {
                    val status = classifyThermalHeadroom(powerManager, headroom, apiLevel)
                    cachedStatus = status
                    lastSampleTimeMs = now
                    return status
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to read thermal headroom: ${e.message}")
            }
        }

        // 2. API 29+ (Android Q): Discrete currentThermalStatus fallback
        if (apiLevel >= Build.VERSION_CODES.Q) {
            try {
                val rawStatus = currentThermalStatusProvider?.invoke() ?: powerManager.currentThermalStatus
                val status = when (rawStatus) {
                    PowerManager.THERMAL_STATUS_NONE,
                    PowerManager.THERMAL_STATUS_LIGHT -> ThermalStatus.COOL
                    PowerManager.THERMAL_STATUS_MODERATE -> ThermalStatus.WARM
                    PowerManager.THERMAL_STATUS_SEVERE -> ThermalStatus.HOT
                    PowerManager.THERMAL_STATUS_CRITICAL,
                    PowerManager.THERMAL_STATUS_EMERGENCY,
                    PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalStatus.CRITICAL
                    else -> ThermalStatus.UNKNOWN
                }
                cachedStatus = status
                lastSampleTimeMs = now
                return status
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to read currentThermalStatus: ${e.message}")
            }
        }

        cachedStatus = ThermalStatus.UNKNOWN
        lastSampleTimeMs = now
        return ThermalStatus.UNKNOWN
    }

    /**
     * Correctly interprets thermal headroom:
     * Lower values mean lower thermal pressure (cooler device).
     * 1.0 is the severe throttling threshold.
     */
    private fun classifyThermalHeadroom(powerManager: PowerManager, headroom: Float, apiLevel: Int): ThermalStatus {
        if (headroom.isNaN() || headroom < 0.0f) {
            return ThermalStatus.UNKNOWN
        }

        // Check for API 35 device-specific thermal headroom thresholds if supported
        if (apiLevel >= 35) {
            try {
                val method = PowerManager::class.java.getMethod("getThermalHeadroomThresholds")
                val thresholds = method.invoke(powerManager) as? FloatArray
                if (thresholds != null && thresholds.isNotEmpty()) {
                    val moderateIdx = PowerManager.THERMAL_STATUS_MODERATE.coerceIn(0, thresholds.lastIndex)
                    val severeIdx = PowerManager.THERMAL_STATUS_SEVERE.coerceIn(0, thresholds.lastIndex)
                    val criticalIdx = PowerManager.THERMAL_STATUS_CRITICAL.coerceIn(0, thresholds.lastIndex)

                    val modThresh = thresholds[moderateIdx]
                    val sevThresh = thresholds[severeIdx]
                    val critThresh = thresholds[criticalIdx]

                    return when {
                        headroom < modThresh -> ThermalStatus.COOL
                        headroom < sevThresh -> ThermalStatus.WARM
                        headroom < critThresh -> ThermalStatus.HOT
                        else -> ThermalStatus.CRITICAL
                    }
                }
            } catch (_: Throwable) {
                // Fall through to standard thresholds
            }
        }

        // Standard ADPF thresholds relative to 1.0 severe throttling threshold
        return when {
            headroom < HEADROOM_WARM_THRESHOLD -> ThermalStatus.COOL
            headroom < HEADROOM_HOT_THRESHOLD -> ThermalStatus.WARM
            headroom < HEADROOM_SEVERE_THRESHOLD -> ThermalStatus.HOT
            else -> ThermalStatus.CRITICAL
        }
    }

    /**
     * Determines optimal CPU thread count bounded by hardware core count,
     * memory headroom, and device thermal state.
     * Guaranteed never to exceed available processors or drop below 1.
     */
    fun getProcessingThreadCount(): Int {
        val cores = availableProcessorsProvider().coerceAtLeast(1)
        val thermal = getThermalStatus()
        val availableRam: Long = availableRamProvider?.invoke()
            ?: BitmapMemoryManager.getAvailableRamMb(context)

        return when {
            cores == 1 -> 1
            thermal == ThermalStatus.CRITICAL || thermal == ThermalStatus.HOT -> 1
            thermal == ThermalStatus.WARM || thermal == ThermalStatus.UNKNOWN || availableRam < 300L -> if (cores < 2) cores else 2
            else -> cores.coerceIn(1, 4)
        }
    }

    /**
     * Bounded, cancellation-aware admission policy.
     * Awaits thermal recovery if device is under severe thermal stress, re-checking periodically.
     *
     * @return true if admitted for processing, false if timed out under severe stress
     */
    suspend fun waitForThermalAdmission(
        maxWaitMs: Long = DEFAULT_MAX_WAIT_MS,
        checkIntervalMs: Long = DEFAULT_CHECK_INTERVAL_MS
    ): Boolean {
        val safeIntervalMs = checkIntervalMs.coerceAtLeast(10L)
        val safeMaxWaitMs = maxWaitMs.coerceAtLeast(0L)
        val startTime = timeProvider()
        while (true) {
            currentCoroutineContext().ensureActive()

            val status = getThermalStatus(forceRefresh = true)
            if (status != ThermalStatus.HOT && status != ThermalStatus.CRITICAL) {
                return true
            }

            val elapsed = timeProvider() - startTime
            if (elapsed >= safeMaxWaitMs) {
                Log.w(TAG, "Thermal wait timed out after ${elapsed}ms (status=$status). Proceeding under bounded fallback.")
                return false
            }

            Log.i(TAG, "Device thermal pressure is $status; pausing for ${safeIntervalMs}ms cooldown (elapsed=${elapsed}ms)")
            delay(safeIntervalMs)
        }
    }

    /**
     * Bounded thermal admission method: awaits thermal cooldown using the bounded admission loop.
     * @return true if admitted for processing, false if timed out under severe thermal stress
     */
    suspend fun waitIfTooHot(): Boolean {
        return waitForThermalAdmission(maxWaitMs = 15000L, checkIntervalMs = 2000L)
    }
}
