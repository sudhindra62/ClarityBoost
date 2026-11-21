package com.clarityboost.app.domain.manager

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class GlobalInferenceQueueTest {

    private val queue = GlobalInferenceQueue()

    @Test
    fun twoDistinctJobIds_cannotExecuteInferenceSimultaneously() = runTest {
        val job1Entered = CompletableDeferred<Unit>()
        val job1CanExit = CompletableDeferred<Unit>()
        val concurrentExecutionDetected = AtomicBoolean(false)
        val activeCallers = AtomicInteger(0)

        val job1 = launch {
            queue.withInferenceLock("job1") {
                val current = activeCallers.incrementAndGet()
                if (current > 1) concurrentExecutionDetected.set(true)
                job1Entered.complete(Unit)
                job1CanExit.await()
                activeCallers.decrementAndGet()
            }
        }

        job1Entered.await()
        assertTrue("Queue must be locked while job1 is in critical section", queue.isLocked())

        val job2 = launch {
            queue.withInferenceLock("job2") {
                val current = activeCallers.incrementAndGet()
                if (current > 1) concurrentExecutionDetected.set(true)
                activeCallers.decrementAndGet()
            }
        }

        // Yield to allow job2 to attempt lock acquisition
        testScheduler.runCurrent()
        assertFalse("job2 must be blocked waiting for lock while job1 holds it", concurrentExecutionDetected.get())

        // Release job1
        job1CanExit.complete(Unit)
        job1.join()
        job2.join()

        assertFalse("No concurrent execution allowed between distinct job IDs", concurrentExecutionDetected.get())
        assertFalse("Lock must be completely free after both jobs complete", queue.isLocked())
    }

    @Test
    fun twoIndependentConcurrentCallers_withSameJobId_cannotExecuteSimultaneously() = runTest {
        val caller1Entered = CompletableDeferred<Unit>()
        val caller1CanExit = CompletableDeferred<Unit>()
        val concurrentExecutionDetected = AtomicBoolean(false)
        val activeCallers = AtomicInteger(0)

        // Caller 1 and Caller 2 call with the SAME job ID concurrently
        val caller1 = launch {
            queue.withInferenceLock("same_job_id_123") {
                val current = activeCallers.incrementAndGet()
                if (current > 1) concurrentExecutionDetected.set(true)
                caller1Entered.complete(Unit)
                caller1CanExit.await()
                activeCallers.decrementAndGet()
            }
        }

        caller1Entered.await()
        assertTrue("Queue must be locked while caller 1 holds it", queue.isLocked())

        val caller2 = launch {
            queue.withInferenceLock("same_job_id_123") {
                val current = activeCallers.incrementAndGet()
                if (current > 1) concurrentExecutionDetected.set(true)
                activeCallers.decrementAndGet()
            }
        }

        // Yield to allow caller 2 to attempt lock acquisition
        testScheduler.runCurrent()
        assertFalse("Caller 2 with same job ID must NOT bypass mutex and run concurrently", concurrentExecutionDetected.get())

        // Release caller 1
        caller1CanExit.complete(Unit)
        caller1.join()
        caller2.join()

        assertFalse("No concurrent execution allowed even with same job ID", concurrentExecutionDetected.get())
        assertFalse("Lock must be completely released after both complete", queue.isLocked())
    }

    @Test
    fun failedJob_releasesLockImmediately() = runTest {
        val jobFailed = AtomicInteger(0)

        try {
            queue.withInferenceLock("job_fail") {
                jobFailed.incrementAndGet()
                throw RuntimeException("Simulated ONNX model execution error")
            }
        } catch (_: Exception) {}

        assertEquals(1, jobFailed.get())
        assertFalse("Lock must be released immediately when a job throws an exception", queue.isLocked())
    }

    @Test
    fun cancelledJob_releasesLockImmediately() = runTest {
        val jobStarted = CompletableDeferred<Unit>()
        val job = launch {
            try {
                queue.withInferenceLock("job_cancel") {
                    jobStarted.complete(Unit)
                    delay(5000)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            }
        }

        jobStarted.await()
        assertTrue("Queue must be locked while job is active", queue.isLocked())

        job.cancel()
        job.join()

        assertFalse("Lock must be released immediately upon coroutine cancellation", queue.isLocked())
    }

    @Test
    fun nextQueuedJob_runsAfterImageFailure() = runTest {
        val jobBFailCompleted = AtomicBoolean(false)

        try {
            queue.withInferenceLock("image_failing_job") {
                throw OutOfMemoryError("Simulated OOM in image worker")
            }
        } catch (_: OutOfMemoryError) {}

        assertFalse("Lock must be released after OOM", queue.isLocked())

        // Next queued job executes successfully
        val result = queue.withInferenceLock("image_next_job") {
            jobBFailCompleted.set(true)
            "success_next"
        }

        assertEquals("success_next", result)
        assertTrue(jobBFailCompleted.get())
        assertFalse(queue.isLocked())
    }

    @Test
    fun crossWorkerSerialization_imageAndVideo_cannotExecuteConcurrently() = runTest {
        val imageStarted = CompletableDeferred<Unit>()
        val imageCanFinish = CompletableDeferred<Unit>()
        val concurrentExecutionDetected = AtomicBoolean(false)
        val activeWorkers = AtomicInteger(0)

        val imageWorkerJob = launch {
            queue.withInferenceLock("image_job_99") {
                val count = activeWorkers.incrementAndGet()
                if (count > 1) concurrentExecutionDetected.set(true)
                imageStarted.complete(Unit)
                imageCanFinish.await()
                activeWorkers.decrementAndGet()
            }
        }

        imageStarted.await()
        assertTrue("Queue must be locked while image inference is running", queue.isLocked())

        val videoWorkerJob = launch {
            queue.withInferenceLock("video_job_88") {
                val count = activeWorkers.incrementAndGet()
                if (count > 1) concurrentExecutionDetected.set(true)
                activeWorkers.decrementAndGet()
            }
        }

        testScheduler.runCurrent()
        assertFalse("Video worker must wait for image worker to finish", concurrentExecutionDetected.get())

        imageCanFinish.complete(Unit)
        imageWorkerJob.join()
        videoWorkerJob.join()

        assertFalse("Image and video inference must NEVER run concurrently", concurrentExecutionDetected.get())
        assertFalse("Queue must be unlocked after both image and video finish", queue.isLocked())
    }

    @Test
    fun sequentialJobs_executeWithoutDeadlock() = runTest {
        val results = mutableListOf<String>()

        for (i in 1..5) {
            val res = queue.withInferenceLock("job_$i") {
                results.add("done_$i")
                "result_$i"
            }
            assertEquals("result_$i", res)
        }

        assertEquals(listOf("done_1", "done_2", "done_3", "done_4", "done_5"), results)
        assertFalse("Queue must not be locked after sequential executions", queue.isLocked())
    }
}
