package com.clarityboost.app.engagement

import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.Calendar
import java.util.Date

class DailyStreakManagerTest {

    private val auth = mock(FirebaseAuth::class.java)
    private val firestore = mock(FirebaseFirestore::class.java)
    private val firebaseUser = mock(FirebaseUser::class.java)
    private val collectionRef = mock(CollectionReference::class.java)
    private val docRef = mock(DocumentReference::class.java)
    private val docSnapshot = mock(DocumentSnapshot::class.java)

    private lateinit var streakManager: DailyStreakManager

    private val testUserId = "test_user_streak_123"

    @Before
    fun setUp() {
        streakManager = DailyStreakManager(auth, firestore)

        `when`(auth.currentUser).thenReturn(firebaseUser)
        `when`(firebaseUser.uid).thenReturn(testUserId)
        `when`(firestore.collection("users")).thenReturn(collectionRef)
        `when`(collectionRef.document(testUserId)).thenReturn(docRef)
        `when`(docRef.get()).thenReturn(Tasks.forResult(docSnapshot))
        `when`(docRef.update(org.mockito.ArgumentMatchers.anyMap<String, Any>())).thenReturn(Tasks.forResult(null))
    }

    private fun getYesterdayDate(): Date {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 12)
        }.time
    }

    private fun getTwoDaysAgoDate(): Date {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -2)
            set(Calendar.HOUR_OF_DAY, 12)
        }.time
    }

    private fun getTodayDate(): Date {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
        }.time
    }

    @Test
    fun unauthenticatedUser_returnsNull(): Unit = runBlocking {
        `when`(auth.currentUser).thenReturn(null)
        val result = streakManager.checkAndUpdateStreak()
        assertNull("Unauthenticated user check should return null", result)
    }

    @Test
    fun firstOpen_lastStreakDateNull_initializesStreakToOne(): Unit = runBlocking {
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(null)
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(0L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(0L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNull("Day 1 has no milestone bonus", milestone)

        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updates = captor.value
        assertEquals(1, updates["currentStreak"])
        assertEquals(1, updates["longestStreak"])
    }

    @Test
    fun consecutiveDay_incrementsStreak(): Unit = runBlocking {
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(Timestamp(getYesterdayDate()))
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(1L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(5L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNull("Day 2 has no milestone", milestone)

        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updates = captor.value
        assertEquals(2, updates["currentStreak"])
        assertEquals(5, updates["longestStreak"]) // longest was 5, 2 <= 5
    }

    @Test
    fun missedDay_resetsStreakToOne(): Unit = runBlocking {
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(Timestamp(getTwoDaysAgoDate()))
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(6L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(10L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNull("Reset to Day 1 has no milestone", milestone)

        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updates = captor.value
        assertEquals(1, updates["currentStreak"])
        assertEquals(10, updates["longestStreak"])
    }

    @Test
    fun sameDayOpen_doesNotChangeStreakOrUpdateFirestore(): Unit = runBlocking {
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(Timestamp(getTodayDate()))
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(4L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(4L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNull("Same day open yields no milestone", milestone)
        // docRef.update should NOT be called since needsUpdate is false
        org.mockito.Mockito.verify(docRef, org.mockito.Mockito.never()).update(org.mockito.ArgumentMatchers.anyMap<String, Any>())
    }

    @Test
    fun reachingDay3_awardsThreeBonusCreditsMilestone(): Unit = runBlocking {
        // Current streak was 2 yesterday, increments to 3 today
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(Timestamp(getYesterdayDate()))
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(2L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(2L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNotNull("Day 3 milestone should be awarded", milestone)
        assertEquals(3, milestone!!.days)
        assertEquals(3, milestone.bonusCredits)

        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updates = captor.value
        assertEquals(3, updates["currentStreak"])
        assertEquals(3, updates["longestStreak"])
        assertNotNull("Bonus credits should be added to dailyCredits", updates["dailyCredits"])
    }

    @Test
    fun reachingDay7_awardsTenBonusCreditsMilestone(): Unit = runBlocking {
        // Current streak was 6 yesterday, increments to 7 today
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(Timestamp(getYesterdayDate()))
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(6L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(6L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNotNull("Day 7 milestone should be awarded", milestone)
        assertEquals(7, milestone!!.days)
        assertEquals(10, milestone.bonusCredits)

        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updates = captor.value
        assertEquals(7, updates["currentStreak"])
        assertEquals(7, updates["longestStreak"])
    }

    @Test
    fun reachingDay30_awardsFiftyBonusCreditsMilestone(): Unit = runBlocking {
        // Current streak was 29 yesterday, increments to 30 today
        `when`(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(Timestamp(getYesterdayDate()))
        `when`(docSnapshot.getLong("currentStreak")).thenReturn(29L)
        `when`(docSnapshot.getLong("longestStreak")).thenReturn(29L)

        val milestone = streakManager.checkAndUpdateStreak()

        assertNotNull("Day 30 milestone should be awarded", milestone)
        assertEquals(30, milestone!!.days)
        assertEquals(50, milestone.bonusCredits)

        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updates = captor.value
        assertEquals(30, updates["currentStreak"])
        assertEquals(30, updates["longestStreak"])
    }
}
