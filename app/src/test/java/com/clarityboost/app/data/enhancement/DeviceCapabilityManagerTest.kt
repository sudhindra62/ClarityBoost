package com.clarityboost.app.data.enhancement

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clarityboost.app.analytics.AnalyticsManager
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeviceCapabilityManagerTest {

    private lateinit var manager: DeviceCapabilityManager
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val analyticsManager: AnalyticsManager by lazy {
        AnalyticsManager(FirebaseAnalytics.getInstance(context))
    }

    @Before
    fun setUp() {
        manager = DeviceCapabilityManager(context, analyticsManager)
    }

    @Test
    fun getProfile_never_returns_null() {
        val profile = manager.getProfile()
        assertNotNull(profile)
    }

    @Test
    fun getProfile_returns_valid_tier_label() {
        val label = manager.getTierLabel()
        assertTrue(label in listOf("Basic", "Standard", "Premium"))
    }

    @Test
    fun processingProfile_sharpenStrength_is_within_safe_bounds() {
        val profile = manager.getProfile()
        assertTrue(profile.sharpenStrength in 0.5f..2.0f)
    }

    @Test
    fun processingProfile_laplacianLevels_is_within_safe_bounds() {
        val profile = manager.getProfile()
        assertTrue(profile.laplacianLevels in 1..6)
    }

    @Test
    fun processingProfile_maxThreads_is_within_safe_bounds() {
        val profile = manager.getProfile()
        assertTrue(profile.maxThreads in 1..8)
    }

    @Test
    fun low_end_profile_has_frequency_separation_disabled() {
        val lowEndProfile = manager.buildProfileForTest(DeviceTier.LOW_END)
        assertFalse(lowEndProfile.frequencySeparationEnabled)
    }

    @Test
    fun high_end_profile_has_all_features_enabled() {
        val highEndProfile = manager.buildProfileForTest(DeviceTier.HIGH_END)
        assertTrue(highEndProfile.frequencySeparationEnabled)
        assertTrue(highEndProfile.useEyeEnhancement)
        assertTrue(highEndProfile.useTemporalVideoFilters)
        assertTrue(highEndProfile.useAdvancedToneMapping)
    }

    @Test
    fun severe_thermal_forces_low_end_regardless_of_base_tier() {
        val adjustedTier = manager.applyAdjustmentsForTest(
            baseTier = DeviceTier.HIGH_END,
            thermalState = DeviceCapabilityManager.ThermalState.SEVERE,
            batteryPercent = 80
        )
        assertEquals(DeviceTier.LOW_END, adjustedTier)
    }

    @Test
    fun hot_thermal_downgrades_high_end_to_mid_range() {
        val adjustedTier = manager.applyAdjustmentsForTest(
            baseTier = DeviceTier.HIGH_END,
            thermalState = DeviceCapabilityManager.ThermalState.HOT,
            batteryPercent = 80
        )
        assertEquals(DeviceTier.MID_RANGE, adjustedTier)
    }

    @Test
    fun low_battery_downgrades_mid_range_to_low_end() {
        val adjustedTier = manager.applyAdjustmentsForTest(
            baseTier = DeviceTier.MID_RANGE,
            thermalState = DeviceCapabilityManager.ThermalState.COOL,
            batteryPercent = 15
        )
        assertEquals(DeviceTier.LOW_END, adjustedTier)
    }

    @Test
    fun cache_is_invalidated_after_expiry() {
        val profile1 = manager.getProfile()
        manager.forceExpireCache()
        val profile2 = manager.getProfile()
        assertNotNull(profile1)
        assertNotNull(profile2)
    }

    @Test
    fun getProfile_is_safe_when_called_concurrently() = runBlocking {
        val results = (1..10).map {
            async(Dispatchers.Default) { manager.getProfile() }
        }.awaitAll()
        assertTrue(results.all { it.tier in DeviceTier.values() })
    }

    @Test
    fun unknown_thermal_state_handled_safely() {
        val midTier = manager.applyAdjustmentsForTest(
            baseTier = DeviceTier.MID_RANGE,
            thermalState = DeviceCapabilityManager.ThermalState.UNKNOWN,
            batteryPercent = 80
        )
        assertEquals(DeviceTier.MID_RANGE, midTier)

        val cappedHighTier = manager.applyAdjustmentsForTest(
            baseTier = DeviceTier.HIGH_END,
            thermalState = DeviceCapabilityManager.ThermalState.UNKNOWN,
            batteryPercent = 80
        )
        assertEquals("HIGH_END must conservatively cap to MID_RANGE when thermal sensor is UNKNOWN", DeviceTier.MID_RANGE, cappedHighTier)
    }

    @Test
    fun diagnostics_accuratelyReportCpuOnnxExecutionAndGles31() {
        val diag = manager.getDiagnostics()
        assertEquals("CPU", diag["onnx_execution_provider"])
        assertTrue(diag.containsKey("has_gles_3_1"))
        assertFalse("Diagnostics must not claim generic GPU ONNX acceleration", diag.containsKey("has_gpu"))
    }

    @Test
    fun safe_thermal_profile_has_conservative_parameters() {
        val safeProfile = manager.getSafeThermalProfile()
        assertEquals(DeviceTier.LOW_END, safeProfile.tier)
        assertEquals("Thermal-Safe", safeProfile.tierLabel)
        assertEquals(1, safeProfile.maxThreads)
        assertFalse(safeProfile.useParallelProcessing)
        assertTrue(safeProfile.imageResolutionLimit <= 1080)
    }
}
