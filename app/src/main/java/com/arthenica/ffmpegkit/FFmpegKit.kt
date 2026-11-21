package com.arthenica.ffmpegkit

object FFmpegKit {
    fun executeAsync(
        command: String,
        completeCallback: (FFmpegSession) -> Unit,
        logCallback: ((Any) -> Unit)?,
        statisticsCallback: (Statistics) -> Unit
    ): FFmpegSession {
        // Mock implementation
        val session = FFmpegSession()
        Thread {
            Thread.sleep(1000)
            statisticsCallback(Statistics(5000f))
            Thread.sleep(1000)
            statisticsCallback(Statistics(10000f))
            completeCallback(session)
        }.start()
        return session
    }

    fun execute(command: String): FFmpegSession {
        return FFmpegSession()
    }

    fun cancel(sessionId: Long) {
        // Mock implementation
    }
}

class FFmpegSession {
    val sessionId: Long = 1L
    val returnCode = ReturnCode(0)
}

class ReturnCode(val value: Int) {
    companion object {
        fun isSuccess(returnCode: ReturnCode): Boolean {
            return returnCode.value == 0
        }
    }
}

class Statistics(val time: Float)
