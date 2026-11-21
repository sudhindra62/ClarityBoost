package com.clarityboost.app.analytics

import android.os.Bundle

sealed class AnalyticsEvent(val eventName: String) {
    open fun toBundle(): Bundle = Bundle()

    data class AppOpen(val source: String) : AnalyticsEvent("app_open") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("source", source)
        }
    }

    data class ScreenView(val screenName: String, val screenClass: String = "") : AnalyticsEvent("screen_view") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("screen_name", screenName)
            putString("screen_class", screenClass)
        }
    }

    data class SubscriptionPurchaseStarted(val plan: String) : AnalyticsEvent("subscription_purchase_started") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("plan", plan)
        }
    }

    data class DeviceTierSelected(
        val tier: String,
        val tierLabel: String = "",
        val ramGb: Float = 0f,
        val cpuCores: Int = 0,
        val thermalState: String = "",
        val batteryPercent: Int = 0,
        val hasGpu: Boolean = false
    ) : AnalyticsEvent("device_tier_selected") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("tier", tier)
            putString("tier_label", tierLabel)
            putFloat("ram_gb", ramGb)
            putInt("cpu_cores", cpuCores)
            putString("thermal_state", thermalState)
            putInt("battery_percent", batteryPercent)
            putBoolean("has_gpu", hasGpu)
        }
    }

    data class ProcessingCompleted(
        val enhancementType: String = "",
        val fileType: String = "image",
        val processingTimeMs: Long = 0L,
        val selectedTier: String = "",
        val thermalStateAtStart: String = "",
        val inputMegapixels: Float = 0f
    ) : AnalyticsEvent("processing_completed") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("enhancement_type", enhancementType)
            putString("file_type", fileType)
            putLong("processing_time_ms", processingTimeMs)
            putString("selected_tier", selectedTier)
            putString("thermal_state_at_start", thermalStateAtStart)
            putFloat("input_megapixels", inputMegapixels)
        }
    }

    data class ThermalThrottleOccurred(
        val originalTier: String,
        val downgradedToTier: String,
        val thermalState: String
    ) : AnalyticsEvent("thermal_throttle_occurred") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("original_tier", originalTier)
            putString("downgraded_to_tier", downgradedToTier)
            putString("thermal_state", thermalState)
        }
    }

    data object ThermalThrottleCount : AnalyticsEvent("thermal_throttle_count")

    data class Error(
        val errorType: String,
        val errorMessage: String,
        val isFatal: Boolean = false
    ) : AnalyticsEvent("error") {
        override fun toBundle(): Bundle = Bundle().apply {
            putString("error_type", errorType)
            putString("error_message", errorMessage)
            putBoolean("is_fatal", isFatal)
        }
    }

    data class Custom(val name: String, val params: Map<String, Any?> = emptyMap()) : AnalyticsEvent(name) {
        override fun toBundle(): Bundle = Bundle().apply {
            for ((key, value) in params) {
                when (value) {
                    is String -> putString(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is Double -> putDouble(key, value)
                    is Boolean -> putBoolean(key, value)
                    else -> putString(key, value?.toString() ?: "")
                }
            }
        }
    }
}
