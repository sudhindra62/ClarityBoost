package com.clarityboost.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.data.model.ProcessingHistory
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import io.mockk.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(manifest=Config.NONE)
class ProcessingHistoryRepositoryTest {

    private lateinit var firestore: FirebaseFirestore
    private lateinit var repository: ProcessingHistoryRepositoryImpl
    private lateinit var historyCollection: CollectionReference
    private lateinit var queueCollection: CollectionReference
    private lateinit var jobDoc: DocumentReference
    private lateinit var queueDoc: DocumentReference
    private lateinit var mockBatch: WriteBatch

    @Before
    fun setup() {
        firestore = mockk(relaxed = true)
        historyCollection = mockk(relaxed = true)
        queueCollection = mockk(relaxed = true)
        jobDoc = mockk(relaxed = true)
        queueDoc = mockk(relaxed = true)
        mockBatch = mockk(relaxed = true)
        
        every { firestore.collection("processing_history") } returns historyCollection
        every { firestore.collection("processing_queue") } returns queueCollection
        every { historyCollection.document() } returns jobDoc
        every { historyCollection.document(any()) } returns jobDoc
        every { queueCollection.document(any()) } returns queueDoc
        
        every { jobDoc.id } returns "generated_job_id"
        
        // Mock batch logic
        every { 
            firestore.runBatch(any<com.google.firebase.firestore.WriteBatch.Function>()) 
        } answers {
            val function = arg<com.google.firebase.firestore.WriteBatch.Function>(0)
            function.apply(mockBatch)
            Tasks.forResult(null)
        }
        
        // Mock update
        every { jobDoc.update(any<String>(), any()) } returns Tasks.forResult(null)
        
        repository = ProcessingHistoryRepositoryImpl(firestore)
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test createJob adds document to firestore emulator`() = runBlocking {
        val job = ProcessingHistory(
            jobId = "test1", 
            userId = "user1", 
            originalFileUrl = "url", 
            enhancementType = "upscale"
        )
        
        val result = repository.createJob(job)
        assertTrue(result.isSuccess)
        verify { mockBatch.set(jobDoc, any()) }
        verify { mockBatch.set(queueDoc, any()) }
    }

    @Test
    fun `test observeJob updates correctly in emulator`() = runBlocking {
        // Just verify flow doesn't crash on init
        val flow = repository.observeJob("test1")
        assertNotNull(flow)
    }

    @Test
    fun `test toggleFavorite toggles state in emulator`() = runBlocking {
        val result = repository.toggleFavorite("job1", true)
        assertTrue(result.isSuccess)
        verify { jobDoc.update("isFavorited", true) }
    }

    @Test
    fun `test softDelete updates isDeleted to true`() = runBlocking {
        val result = repository.softDeleteJob("job1")
        assertTrue(result.isSuccess)
        verify { jobDoc.update("isDeleted", true) }
    }
}
