package com.clarityboost.app.data.enhancement

import android.content.Context
import android.os.Build
import com.clarityboost.app.utils.BitmapMemoryManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EnhancementQualitySelector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val throttler: ProcessingThrottler
) {
    data class ProcessingConfig(
        val pyramidLevels: Int,          // 2, 3, or 4
        val maxInputMegapixels: Int,     // 4, 6, 8, or 10
        val useGuidedFilter: Boolean,
        val guidedFilterRadius: Int,
        val useTfLite: Boolean,
        val textureRecovery: Boolean,
        val description: String          // For analytics logging
    )

    fun selectConfig(): ProcessingConfig {
        val ram = BitmapMemoryManager.getAvailableRamMb(context)
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            throttler.getThermalStatus() else ProcessingThrottler.ThermalStatus.UNKNOWN
        val cpuCores = Runtime.getRuntime().availableProcessors()
        
        return when {
            // Critical thermal or very low RAM — absolute minimum
            thermal == ProcessingThrottler.ThermalStatus.CRITICAL || ram < 150 ->
                ProcessingConfig(pyramidLevels=2, maxInputMegapixels=4,
                    useGuidedFilter=false, guidedFilterRadius=0, useTfLite=false,
                    textureRecovery=false, description="minimal")
            // Warm/hot or low RAM — reduced quality
            thermal == ProcessingThrottler.ThermalStatus.HOT || ram < 300 || cpuCores <= 4 ->
                ProcessingConfig(pyramidLevels=3, maxInputMegapixels=6,
                    useGuidedFilter=true, guidedFilterRadius=8, useTfLite=false,
                    textureRecovery=true, description="reduced")
            // Normal mid-range — standard quality
            ram < 600 ->
                ProcessingConfig(pyramidLevels=4, maxInputMegapixels=8,
                    useGuidedFilter=true, guidedFilterRadius=12, useTfLite=true,
                    textureRecovery=true, description="standard")
            // High-end device — full quality
            else ->
                ProcessingConfig(pyramidLevels=4, maxInputMegapixels=10,
                    useGuidedFilter=true, guidedFilterRadius=16, useTfLite=true,
                    textureRecovery=true, description="full")
        }
    }
}
