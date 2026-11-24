package com.clarityboost.app.domain.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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

    @Volatile
    private var activeJobId: String? = null

    // Pair of jobId to its admission ticket (CompletableDeferred)
    private val pendingQueue = ArrayList<Pair<String, CompletableDeferred<Unit>>>()

    /**
     * Executes [block] exclusively under the bounded global inference lock.
     *
     * If an active job is already executing and fewer than [MAX_PENDING] (3) jobs are waiting,
     * this caller enqueues in FIFO order. If [MAX_PENDING] is exceeded, throws [InferenceQueueBusyException].
     */
    suspend fun <T> withInferenceLock(jobId: String, block: suspend () -> T): T {
        val ticket: CompletableDeferred<Unit>?

        synchronized(stateLock) {
            if (activeJobId == null) {
                // No active job running — immediately admit this caller
                activeJobId = jobId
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
                pendingQueue.add(jobId to deferred)
                ticket = deferred
                logSafely("Job $jobId admitted to pending queue in position ${pendingQueue.size} (active='$activeJobId')")
            }
        }

        // If not immediately admitted, await the admission ticket outside the synchronized lock
        if (ticket != null) {
            try {
                ticket.await()
            } catch (e: CancellationException) {
                // Coroutine was cancelled while waiting in queue: safely remove from pending list
                synchronized(stateLock) {
                    val removed = pendingQueue.removeIf { it.second == ticket }
                    if (removed) {
                        logSafely("Waiting job $jobId cancelled and removed from pending queue (remaining pending=${pendingQueue.size})")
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
                logSafely("Job $jobId releasing global inference lock")
                activeJobId = null
                if (pendingQueue.isNotEmpty()) {
                    val next = pendingQueue.removeAt(0)
                    activeJobId = next.first
                    logSafely("Admitting next queued job ${next.first} (remaining pending=${pendingQueue.size})")
                    next.second.complete(Unit)
                } else {
                    logSafely("Global inference lock is now completely idle")
                }
            }
        }
    }

    private fun logSafely(msg: String) {
        try {
            android.util.Log.i(TAG, msg)
        } catch (_: Throwable) {}
    }

    fun isLocked(): Boolean = synchronized(stateLock) { activeJobId != null }

    fun getActiveJobId(): String? = synchronized(stateLock) { activeJobId }

    fun getPendingCount(): Int = synchronized(stateLock) { pendingQueue.size }

    fun getPendingJobIds(): List<String> = synchronized(stateLock) { pendingQueue.map { it.first } }

    fun getMaxActive(): Int = MAX_ACTIVE

    fun getMaxPending(): Int = MAX_PENDING
}
