package com.clarityboost.app.data.repository

import com.clarityboost.app.domain.model.NotificationPreferences
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.*
import java.util.Calendar

class NotificationPreferencesRepositoryTest {

    private lateinit var firestore: FirebaseFirestore
    private lateinit var repository: NotificationPreferencesRepository

    @Before
    fun setup() {
        firestore = mock()
        repository = NotificationPreferencesRepository(firestore)
    }

    @Test
    fun `test quiet hours active detection - outside quiet hours`() {
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = true,
            notifQuietHoursStart = 22,
            notifQuietHoursEnd = 7
        )
        // 15:00 is outside quiet hours
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 15)
        calendar.set(Calendar.MINUTE, 0)
        
        val isActive = repository.isQuietHoursActive(prefs, calendar)
        assertFalse(isActive)
    }

    @Test
    fun `test quiet hours active detection - inside quiet hours (midnight crossover)`() {
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = true,
            notifQuietHoursStart = 22,
            notifQuietHoursEnd = 7
        )
        
        // 23:00 is inside quiet hours
        val cal1 = Calendar.getInstance()
        cal1.set(Calendar.HOUR_OF_DAY, 23)
        cal1.set(Calendar.MINUTE, 0)
        assertTrue(repository.isQuietHoursActive(prefs, cal1))
        
        // 02:00 is inside quiet hours
        val cal2 = Calendar.getInstance()
        cal2.set(Calendar.HOUR_OF_DAY, 2)
        cal2.set(Calendar.MINUTE, 0)
        assertTrue(repository.isQuietHoursActive(prefs, cal2))
    }

    @Test
    fun `test quiet hours active detection - disabled`() {
        val prefs = NotificationPreferences(
            notifQuietHoursEnabled = false,
            notifQuietHoursStart = 22,
            notifQuietHoursEnd = 7
        )
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 2)
        cal.set(Calendar.MINUTE, 0)
        assertFalse(repository.isQuietHoursActive(prefs, cal))
    }
}
