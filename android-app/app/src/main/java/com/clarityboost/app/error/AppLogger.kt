package com.clarityboost.app.error

import timber.log.Timber

object AppLogger {
    fun d(tag: String, message: String) {
        Timber.tag(tag).d(message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Timber.tag(tag).e(throwable, message)
    }

    fun i(tag: String, message: String) {
        Timber.tag(tag).i(message)
    }

    fun analytics(event: String) {
        Timber.tag("Analytics").i(event)
    }
}
