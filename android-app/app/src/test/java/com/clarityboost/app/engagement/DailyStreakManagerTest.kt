package com.clarityboost.app.engagement

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyMap
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Calendar

class DailyStreakManagerTest {

    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var manager: DailyStreakManager
    private lateinit var user: FirebaseUser
    private lateinit var collectionRef: CollectionReference
    private lateinit var docRef: DocumentReference
    private lateinit var docSnapshot: DocumentSnapshot

    @Before
    fun setup() {
        auth = mock()
        firestore = mock()
        user = mock()
        collectionRef = mock()
        docRef = mock()
        docSnapshot = mock()

        whenever(auth.currentUser).thenReturn(user)
        whenever(user.uid).thenReturn("test_uid")
        whenever(firestore.collection("users")).thenReturn(collectionRef)
        whenever(collectionRef.document("test_uid")).thenReturn(docRef)
        
        manager = DailyStreakManager(auth, firestore)
    }

    @Test
    fun `test streak increments on consecutive days`() = runTest {
        // Set last open to yesterday
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
        val yesterdayTimestamp = com.google.firebase.Timestamp(yesterday)
        
        whenever(docRef.get()).thenReturn(Tasks.forResult(docSnapshot))
        whenever(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(yesterdayTimestamp)
        whenever(docSnapshot.getLong("currentStreak")).thenReturn(2L)
        whenever(docSnapshot.getLong("longestStreak")).thenReturn(5L)
        whenever(docRef.update(anyMap<String, Any>())).thenReturn(Tasks.forResult(null))

        val milestone = manager.checkAndUpdateStreak()
        
        verify(docRef).update(org.mockito.kotlin.check { updates ->
            assertEquals(3, updates["currentStreak"])
            assertEquals(5, updates["longestStreak"])
        })
        
        // Milestone 3 reached
        assertNotNull(milestone)
        assertEquals(3, milestone?.days)
        assertEquals(3, milestone?.bonusCredits)
    }

    @Test
    fun `test streak resets after missing a day`() = runTest {
        // Set last open to 2 days ago
        val twoDaysAgo = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -2) }.time
        val timestamp = com.google.firebase.Timestamp(twoDaysAgo)
        
        whenever(docRef.get()).thenReturn(Tasks.forResult(docSnapshot))
        whenever(docSnapshot.getTimestamp("lastStreakDate")).thenReturn(timestamp)
        whenever(docSnapshot.getLong("currentStreak")).thenReturn(5L)
        whenever(docSnapshot.getLong("longestStreak")).thenReturn(5L)
        whenever(docRef.update(anyMap<String, Any>())).thenReturn(Tasks.forResult(null))

        val milestone = manager.checkAndUpdateStreak()
        
        verify(docRef).update(org.mockito.kotlin.check { updates ->
            assertEquals(1, updates["currentStreak"])
            assertEquals(5, updates["longestStreak"])
        })
        
        assertNull(milestone)
    }
}
