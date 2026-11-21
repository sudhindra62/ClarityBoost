package com.clarityboost.app.domain.manager

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GlobalInferenceQueue @Inject constructor() {

    companion object {
        private const val TAG = "GlobalInferenceQueue"
    }

    private val inferenceMutex = Mutex()

    /**
     * Executes the given [block] exclusively under the global neural network inference lock.
     * Guarantees that only one AI inference job executes at any given time, preventing OOM
     * and hardware contention on budget and mid-tier SoCs.
     *
     * Strict single-owner locking:
     * Every caller (whether using distinct job IDs or the same job ID from concurrent callers)
     * acquires the global mutex sequentially.
     *
     * Ensures strict failure isolation: if a job throws an exception or is cancelled,
     * the lock is immediately released in `finally`, allowing queued successor jobs to proceed
     * without cascading failure or cancellation.
     */
    suspend fun <T> withInferenceLock(jobId: String, block: suspend () -> T): T {
        logSafely("Job $jobId waiting for global inference lock...")
        return inferenceMutex.withLock {
            logSafely("Job $jobId acquired global inference lock")
            try {
                block()
            } finally {
                logSafely("Job $jobId released global inference lock")
            }
        }
    }

    private fun logSafely(msg: String) {
        try {
            android.util.Log.i(TAG, msg)
        } catch (_: Throwable) {}
    }

    fun isLocked(): Boolean = inferenceMutex.isLocked
}
