package com.clarityboost.app.domain.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thrown when the global inference queue has reached its maximum pending capacity.
 */
class InferenceQueueBusyException(
    message: String = "Inference queue is saturated: 1 active, 3 pending tasks. Please retry shortly."
) : IllegalStateException(message)

/**
 * Bounded local inference admission queue.
 *
 * Guarantees:
 * 1. Strict single-task active execution: Maximum 1 heavy neural inference task at any time.
 * 2. Strict bounded pending admission: Maximum 3 pending jobs queued.
 * 3. Immediate BUSY rejection: Rejects excess requests with [InferenceQueueBusyException].
 * 4. Cancellation propagation: Cancelled waiting coroutines safely unregister without leaking capacity.
 * 5. Strict FIFO execution order among queued tasks.
 * 6. Thread-safe lock state isolation and comprehensive observability.
 */
@Singleton
class GlobalInferenceQueue @Inject constructor() {

    companion object {
        private const val TAG = "GlobalInferenceQueue"
        const val MAX_ACTIVE = 1
        const val MAX_PENDING = 3
    }

    private val stateLock = Any()

    private data class QueuedWaiter(
        val jobId: String,
        val token: Long,
        val ticket: CompletableDeferred<Unit>
    )

    @Volatile
    private var activeJobId: String? = null

    private var activeToken: Long = 0L
    private var nextToken: Long = 0L

    private val pendingQueue = ArrayList<QueuedWaiter>()

    /**
     * Executes [block] exclusively under the bounded global inference lock.
     *
     * If an active job is already executing and fewer than [MAX_PENDING] (3) jobs are waiting,
     * this caller enqueues in FIFO order. If [MAX_PENDING] is exceeded, throws [InferenceQueueBusyException].
     */
    suspend fun <T> withInferenceLock(jobId: String, block: suspend () -> T): T {
        val myToken: Long
        val ticket: CompletableDeferred<Unit>?

        synchronized(stateLock) {
            myToken = ++nextToken
            if (activeJobId == null) {
                // No active job running — immediately admit this caller
                activeJobId = jobId
                activeToken = myToken
                ticket = null
                logSafely("Job $jobId immediately acquired global inference lock (active=1, pending=${pendingQueue.size})")
            } else {
                // An active job is currently executing
                if (pendingQueue.size >= MAX_PENDING) {
                    val active = activeJobId
                    val pendingCount = pendingQueue.size
                    logSafely("Job $jobId rejected: inference queue busy (active='$active', pending=$pendingCount, limit=$MAX_PENDING)")
                    throw InferenceQueueBusyException(
                        "Inference queue saturated: active job '$active', $pendingCount pending jobs already queued (max limit $MAX_PENDING)"
                    )
                }

                // Enqueue in FIFO order
                val deferred = CompletableDeferred<Unit>()
                pendingQueue.add(QueuedWaiter(jobId, myToken, deferred))
                ticket = deferred
                logSafely("Job $jobId admitted to pending queue in position ${pendingQueue.size} (active='$activeJobId')")
            }
        }

        // If not immediately admitted, await the admission ticket outside the synchronized lock
        if (ticket != null) {
            try {
                ticket.await()
                currentCoroutineContext().ensureActive()
            } catch (e: CancellationException) {
                synchronized(stateLock) {
                    val removed = pendingQueue.removeIf { it.token == myToken }
                    if (removed) {
                        logSafely("Waiting job $jobId cancelled and removed from pending queue (remaining pending=${pendingQueue.size})")
                    } else if (activeToken == myToken) {
                        // Handover cancellation race: lock ownership had already been transferred to this waiter
                        // before it resumed past ticket.await(). Release the lock immediately and wake next FIFO waiter.
                        logSafely("Handed-over job $jobId cancelled before entering critical section; advancing queue")
                        advanceQueueLocked()
                    }
                }
                throw e
            }
        }

        // Critical section: execute the heavy neural inference block
        try {
            return block()
        } finally {
            synchronized(stateLock) {
                if (activeToken == myToken) {
                    logSafely("Job $jobId releasing global inference lock")
                    advanceQueueLocked()
                }
            }
        }
    }

    private fun advanceQueueLocked() {
        activeJobId = null
        activeToken = 0L
        while (pendingQueue.isNotEmpty()) {
            val next = pendingQueue.removeAt(0)
            if (next.ticket.isCancelled) {
                logSafely("Skipping already-cancelled waiter ${next.jobId}")
                continue
            }
            activeJobId = next.jobId
            activeToken = next.token
            if (next.ticket.complete(Unit)) {
                logSafely("Admitting next queued job ${next.jobId} (remaining pending=${pendingQueue.size})")
                return
            }
            activeJobId = null
            activeToken = 0L
        }
        logSafely("Global inference lock is now completely idle")
    }

    private fun logSafely(msg: String) {
        try {
            android.util.Log.i(TAG, msg)
        } catch (_: Throwable) {}
    }

    fun isLocked(): Boolean = synchronized(stateLock) { activeJobId != null }

    fun getActiveJobId(): String? = synchronized(stateLock) { activeJobId }

    fun getPendingCount(): Int = synchronized(stateLock) { pendingQueue.size }

    fun getPendingJobIds(): List<String> = synchronized(stateLock) { pendingQueue.map { it.jobId } }

    fun getMaxActive(): Int = MAX_ACTIVE

    fun getMaxPending(): Int = MAX_PENDING
}
