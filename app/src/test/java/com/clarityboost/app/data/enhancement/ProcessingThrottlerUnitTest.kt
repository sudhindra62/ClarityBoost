package com.clarityboost.app.data.enhancement

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ProcessingThrottlerUnitTest {

    private lateinit var context: Context
    private lateinit var throttler: ProcessingThrottler
    private val powerManager = mock<PowerManager>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        throttler = ProcessingThrottler(context)
        throttler.powerManagerProvider = { powerManager }
        throttler.apiLevelProvider = { Build.VERSION_CODES.R } // Default to API 30 (Android R)
    }

    @Test
    fun `thermal headroom 0_0 classifies as COOL`() {
        throttler.thermalHeadroomProvider = { 0.0f }
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.COOL, status)
    }

    @Test
    fun `thermal headroom 0_50 classifies as COOL`() {
        throttler.thermalHeadroomProvider = { 0.50f }
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.COOL, status)
    }

    @Test
    fun `thermal headroom 0_80 classifies as WARM`() {
        throttler.thermalHeadroomProvider = { 0.80f }
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.WARM, status)
    }

    @Test
    fun `thermal headroom 0_92 classifies as HOT`() {
        throttler.thermalHeadroomProvider = { 0.92f }
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.HOT, status)
    }

    @Test
    fun `thermal headroom 1_00 severe threshold classifies as CRITICAL`() {
        throttler.thermalHeadroomProvider = { 1.00f }
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.CRITICAL, status)
    }

    @Test
    fun `thermal headroom 1_25 above severe threshold classifies as CRITICAL`() {
        throttler.thermalHeadroomProvider = { 1.25f }
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.CRITICAL, status)
    }

    @Test
    fun `thermal headroom NaN falls back to currentThermalStatus`() {
        throttler.thermalHeadroomProvider = { Float.NaN }
        throttler.currentThermalStatusProvider = { PowerManager.THERMAL_STATUS_MODERATE }
        
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.WARM, status)
    }

    @Test
    fun `thermal headroom negative falls back to currentThermalStatus`() {
        throttler.thermalHeadroomProvider = { -1.0f }
        throttler.currentThermalStatusProvider = { PowerManager.THERMAL_STATUS_SEVERE }
        
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.HOT, status)
    }

    @Test
    fun `unsupported pre-Q API level returns UNKNOWN`() {
        throttler.apiLevelProvider = { Build.VERSION_CODES.P } // API 28
        val status = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.UNKNOWN, status)
    }

    @Test
    fun `sample caching returns cached status within TTL`() {
        var currentTime = 1000L
        throttler.timeProvider = { currentTime }

        throttler.thermalHeadroomProvider = { 0.20f }
        val firstSample = throttler.getThermalStatus(forceRefresh = true)
        assertEquals(ProcessingThrottler.ThermalStatus.COOL, firstSample)

        // Change hardware state without advancing past TTL
        throttler.thermalHeadroomProvider = { 1.50f }
        currentTime += 1000L // 1000ms elapsed < 2000ms TTL

        val cachedSample = throttler.getThermalStatus(forceRefresh = false)
        assertEquals(ProcessingThrottler.ThermalStatus.COOL, cachedSample)

        // Advance past TTL
        currentTime += 1500L // Total 2500ms elapsed > 2000ms TTL
        val freshSample = throttler.getThermalStatus(forceRefresh = false)
        assertEquals(ProcessingThrottler.ThermalStatus.CRITICAL, freshSample)
    }

    @Test
    fun `thread count bounded by 1 core on single-core device`() {
        throttler.availableProcessorsProvider = { 1 }
        throttler.thermalHeadroomProvider = { 0.10f } // COOL
        throttler.availableRamProvider = { 2048L }

        val threads = throttler.getProcessingThreadCount()
        assertEquals(1, threads)
    }

    @Test
    fun `thread count reduced to 1 under CRITICAL thermal status`() {
        throttler.availableProcessorsProvider = { 8 }
        throttler.thermalHeadroomProvider = { 1.10f } // CRITICAL
        throttler.availableRamProvider = { 4096L }

        val threads = throttler.getProcessingThreadCount()
        assertEquals(1, threads)
    }

    @Test
    fun `thread count reduced to 1 under HOT thermal status`() {
        throttler.availableProcessorsProvider = { 8 }
        throttler.thermalHeadroomProvider = { 0.92f } // HOT
        throttler.availableRamProvider = { 4096L }

        val threads = throttler.getProcessingThreadCount()
        assertEquals(1, threads)
    }

    @Test
    fun `thread count capped at 2 under WARM thermal status`() {
        throttler.availableProcessorsProvider = { 8 }
        throttler.thermalHeadroomProvider = { 0.80f } // WARM
        throttler.availableRamProvider = { 4096L }

        val threads = throttler.getProcessingThreadCount()
        assertEquals(2, threads)
    }

    @Test
    fun `thread count caps at 4 on high core device under COOL status`() {
        throttler.availableProcessorsProvider = { 12 }
        throttler.thermalHeadroomProvider = { 0.20f } // COOL
        throttler.availableRamProvider = { 8192L }

        val threads = throttler.getProcessingThreadCount()
        assertEquals(4, threads)
    }

    @Test
    fun `waitForThermalAdmission returns immediately if already COOL`() = runBlocking {
        throttler.thermalHeadroomProvider = { 0.20f }
        val admitted = throttler.waitForThermalAdmission(maxWaitMs = 5000L, checkIntervalMs = 100L)
        assertTrue(admitted)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `waitForThermalAdmission respects coroutine cancellation`() = runTest {
        throttler.thermalHeadroomProvider = { 1.20f } // CRITICAL
        var waitCancelled = false

        val job = launch {
            try {
                throttler.waitForThermalAdmission(maxWaitMs = 10000L, checkIntervalMs = 200L)
            } catch (e: CancellationException) {
                waitCancelled = true
                throw e
            }
        }

        testScheduler.advanceTimeBy(300L)
        job.cancelAndJoin()

        assertTrue("Expected waitForThermalAdmission to handle coroutine cancellation", waitCancelled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `waitIfTooHot returns true when cool and false on timeout`() = runTest {
        throttler.thermalHeadroomProvider = { 0.20f }
        val admittedCool = throttler.waitIfTooHot()
        assertTrue("Cool device should be immediately admitted", admittedCool)

        throttler.timeProvider = { testScheduler.currentTime }
        throttler.thermalHeadroomProvider = { 1.50f } // Critical
        // Deterministic timeout driven by virtual time (no real wall-clock sleep or infinite loop)
        val admittedTimeout = throttler.waitForThermalAdmission(maxWaitMs = 500L, checkIntervalMs = 100L)
        assertFalse("Thermal wait should return false on timeout", admittedTimeout)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `waitForThermalAdmission admits once device cools mid-wait`() = runTest {
        throttler.timeProvider = { testScheduler.currentTime }
        var pollCount = 0
        throttler.thermalHeadroomProvider = {
            pollCount++
            if (pollCount >= 3) 0.25f else 1.25f // CRITICAL twice, then COOL
        }

        val admitted = throttler.waitForThermalAdmission(maxWaitMs = 1000L, checkIntervalMs = 100L)
        assertTrue("Device cooling during bounded wait should be admitted", admitted)
        assertEquals(3, pollCount)
    }

    @Test
    fun `thread count conservatively capped under UNKNOWN thermal status`() {
        throttler.availableProcessorsProvider = { 12 }
        throttler.thermalHeadroomProvider = { -1.0f } // NaN/negative -> UNKNOWN pre-R
        throttler.currentThermalStatusProvider = { -1 }
        throttler.availableRamProvider = { 8192L }

        val threads = throttler.getProcessingThreadCount()
        assertEquals(2, threads)
    }
}
