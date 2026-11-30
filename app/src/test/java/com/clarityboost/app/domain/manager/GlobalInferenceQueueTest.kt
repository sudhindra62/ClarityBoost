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

    @Test
    fun boundedCapacity_rejectsExcessRequestsWithBusyException() = runTest {
        val activeStarted = CompletableDeferred<Unit>()
        val activeCanFinish = CompletableDeferred<Unit>()

        // 1 active job
        val activeJob = launch {
            queue.withInferenceLock("active_job") {
                activeStarted.complete(Unit)
                activeCanFinish.await()
            }
        }
        activeStarted.await()
        assertEquals("active_job", queue.getActiveJobId())
        assertEquals(0, queue.getPendingCount())

        // 3 pending jobs (filling MAX_PENDING capacity)
        val pending1 = launch { queue.withInferenceLock("pending_1") { } }
        val pending2 = launch { queue.withInferenceLock("pending_2") { } }
        val pending3 = launch { queue.withInferenceLock("pending_3") { } }
        testScheduler.runCurrent()

        assertEquals(3, queue.getPendingCount())
        assertEquals(listOf("pending_1", "pending_2", "pending_3"), queue.getPendingJobIds())

        // 4th pending request exceeds MAX_PENDING -> must immediately throw InferenceQueueBusyException
        var busyThrown = false
        try {
            queue.withInferenceLock("overflow_job") { }
        } catch (e: InferenceQueueBusyException) {
            busyThrown = true
            assertTrue(e.message!!.contains("saturated") || e.message!!.contains("busy"))
        }

        assertTrue("Excess request beyond capacity must throw InferenceQueueBusyException", busyThrown)
        assertEquals(3, queue.getPendingCount()) // Capacity remains bounded at 3

        // Complete active job and let queue drain
        activeCanFinish.complete(Unit)
        activeJob.join()
        pending1.join()
        pending2.join()
        pending3.join()

        assertEquals(0, queue.getPendingCount())
        assertFalse(queue.isLocked())
    }

    @Test
    fun cancellationWhileQueued_removesJobWithoutSlotLeak() = runTest {
        val activeStarted = CompletableDeferred<Unit>()
        val activeCanFinish = CompletableDeferred<Unit>()

        val activeJob = launch {
            queue.withInferenceLock("active_blocker") {
                activeStarted.complete(Unit)
                activeCanFinish.await()
            }
        }
        activeStarted.await()

        val queuedJob = launch {
            queue.withInferenceLock("queued_to_cancel") { }
        }
        testScheduler.runCurrent()

        assertEquals(1, queue.getPendingCount())
        assertEquals(listOf("queued_to_cancel"), queue.getPendingJobIds())

        // Cancel waiting coroutine
        queuedJob.cancel()
        queuedJob.join()

        // Waiting slot is freed immediately upon cancellation
        assertEquals(0, queue.getPendingCount())
        assertTrue(queue.getPendingJobIds().isEmpty())

        activeCanFinish.complete(Unit)
        activeJob.join()
        assertFalse(queue.isLocked())
    }

    @Test
    fun fifoExecutionOrder_isStrictlyPreserved() = runTest {
        val activeStarted = CompletableDeferred<Unit>()
        val activeCanFinish = CompletableDeferred<Unit>()
        val executionOrder = mutableListOf<String>()

        val activeJob = launch {
            queue.withInferenceLock("job_first") {
                executionOrder.add("job_first")
                activeStarted.complete(Unit)
                activeCanFinish.await()
            }
        }
        activeStarted.await()

        val j1 = launch { queue.withInferenceLock("fifo_1") { executionOrder.add("fifo_1") } }
        val j2 = launch { queue.withInferenceLock("fifo_2") { executionOrder.add("fifo_2") } }
        val j3 = launch { queue.withInferenceLock("fifo_3") { executionOrder.add("fifo_3") } }
        testScheduler.runCurrent()

        assertEquals(listOf("fifo_1", "fifo_2", "fifo_3"), queue.getPendingJobIds())

        activeCanFinish.complete(Unit)
        activeJob.join()
        j1.join()
        j2.join()
        j3.join()

        assertEquals(listOf("job_first", "fifo_1", "fifo_2", "fifo_3"), executionOrder)
    }

    @Test
    fun handoverCancellationRace_releasesLockAndAdmitsNextWaiter() = runTest {
        val activeStarted = CompletableDeferred<Unit>()
        val activeCanFinish = CompletableDeferred<Unit>()
        val executionOrder = mutableListOf<String>()

        val jobA = launch {
            queue.withInferenceLock("job_A") {
                executionOrder.add("job_A")
                activeStarted.complete(Unit)
                activeCanFinish.await()
            }
        }
        activeStarted.await()

        val jobBEntered = CompletableDeferred<Boolean>()
        val jobB = launch {
            try {
                queue.withInferenceLock("job_B") {
                    jobBEntered.complete(true)
                    executionOrder.add("job_B")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                jobBEntered.complete(false)
                throw e
            }
        }
        val jobC = launch {
            queue.withInferenceLock("job_C") {
                executionOrder.add("job_C")
            }
        }
        testScheduler.runCurrent()

        assertEquals(listOf("job_B", "job_C"), queue.getPendingJobIds())

        // Cancel Job B right as Job A finishes (classic handover window race)
        jobB.cancel()
        activeCanFinish.complete(Unit)
        jobA.join()
        jobB.join()
        jobC.join()

        assertFalse("Cancelled handed-over job B must not enter block", jobBEntered.await())
        assertEquals(listOf("job_A", "job_C"), executionOrder)
        assertFalse("Queue lock must not remain orphaned after handover cancellation", queue.isLocked())
        assertEquals(0, queue.getPendingCount())
    }
}
