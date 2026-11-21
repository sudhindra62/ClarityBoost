package com.clarityboost.app.data.repository

import com.clarityboost.app.domain.model.NotificationPreferences
import com.google.firebase.firestore.FirebaseFirestore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import java.util.Calendar

class NotificationPreferencesRepositoryTest {

    private lateinit var repository: NotificationPreferencesRepository
    private val firestore = mock(FirebaseFirestore::class.java)

    @Before
    fun setUp() {
        repository = NotificationPreferencesRepository(firestore)
    }

    private fun createCalendarAtHour(hourOfDay: Int, minute: Int = 0): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    @Test
    fun defaultPreferences_haveExpectedValues() {
        val prefs = NotificationPreferences()
        assertTrue("Enhancement complete alerts should default to true", prefs.notifEnhancementComplete)
        assertTrue("Enhancement failed alerts should default to true", prefs.notifEnhancementFailed)
        assertTrue("Credits low alerts should default to true", prefs.notifCreditsLow)
        assertFalse("Credits reset alerts should default to false", prefs.notifCreditsReset)
        assertTrue("Subscription alerts should default to true", prefs.notifSubscriptionAlerts)
        assertFalse("Promotions should default to false", prefs.notifPromotions)
        assertFalse("Quiet hours should default to disabled", prefs.notifQuietHoursEnabled)
        assertEquals("Default quiet hours start should be 22 (10 PM)", 22, prefs.notifQuietHoursStart)
        assertEquals("Default quiet hours end should be 8 (8 AM)", 8, prefs.notifQuietHoursEnd)
    }

    @Test
    fun isQuietHoursActive_whenQuietHoursDisabled_alwaysReturnsFalse() {
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = false,
            notifQuietHoursStart = 22,
            notifQuietHoursEnd = 8
        )

        // Test across various hours: night, morning, afternoon
        val hours = listOf(0, 4, 8, 12, 16, 22, 23)
        for (hour in hours) {
            val cal = createCalendarAtHour(hour)
            assertFalse("Quiet hours should be inactive when disabled at hour $hour", repository.isQuietHoursActive(prefs, cal))
        }
    }

    @Test
    fun isQuietHoursActive_sameDayQuietHours_handlesBoundsCorrectly() {
        // Daytime quiet hours: 13:00 to 17:00 (1 PM to 5 PM)
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = true,
            notifQuietHoursStart = 13,
            notifQuietHoursEnd = 17
        )

        // Before quiet hours
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(12, 59)))
        // Boundary start
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(13, 0)))
        // Middle of quiet hours
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(15, 30)))
        // Inside quiet hours at 16:59
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(16, 59)))
        // Boundary end: exactly at 17:00, quiet hours ends
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(17, 0)))
        // After quiet hours
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(18, 0)))
    }

    @Test
    fun isQuietHoursActive_midnightCrossover_handlesEveningNightAndMorning() {
        // Midnight crossover: 22:00 to 08:00 (10 PM to 8 AM)
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = true,
            notifQuietHoursStart = 22,
            notifQuietHoursEnd = 8
        )

        // Evening before quiet hours
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(21, 59)))
        // At start boundary (22:00)
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(22, 0)))
        // Late evening (23:30)
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(23, 30)))
        // Midnight (00:00)
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(0, 0)))
        // Middle of night (03:15)
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(3, 15)))
        // Early morning before end (07:59)
        assertTrue(repository.isQuietHoursActive(prefs, createCalendarAtHour(7, 59)))
        // End boundary: at 08:00 quiet hours ends
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(8, 0)))
        // Mid-morning (09:00)
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(9, 0)))
        // Afternoon (14:00)
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(14, 0)))
    }

    @Test
    fun isQuietHoursActive_equalStartAndEnd_returnsFalse() {
        // Edge case: 22 to 22 (duration 0)
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = true,
            notifQuietHoursStart = 22,
            notifQuietHoursEnd = 22
        )

        // 22 in 22 until 22 is empty range
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(22, 0)))
        assertFalse(repository.isQuietHoursActive(prefs, createCalendarAtHour(12, 0)))
    }
}
