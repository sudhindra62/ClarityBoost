package com.clarityboost.app.notification

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

data class InAppMessage(
    val title: String,
    val body: String,
    val type: String?,
    val data: Map<String, String>
)

object FcmMessageReceiver {
    val incomingMessages = MutableSharedFlow<InAppMessage>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
}
