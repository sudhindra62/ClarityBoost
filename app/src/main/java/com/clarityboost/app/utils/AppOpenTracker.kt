package com.clarityboost.app.utils

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.clarityboost.app.notification.LocalNotificationScheduler
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelChildren

@Singleton
class AppOpenTracker @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val notificationScheduler: LocalNotificationScheduler
) : DefaultLifecycleObserver {

    private var sessionTracked = false
    private val appScope = CoroutineScope(Dispatchers.Default)
    private var backgroundTask: Job? = null

    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        backgroundTask?.cancel()
        
        // Dispatch WorkManager calls to IO dispatcher to prevent Main thread ANR during cold boot
        appScope.launch(Dispatchers.IO) {
            try {
                notificationScheduler.cancelIdleReminder()
                notificationScheduler.scheduleDailyCreditsReminder()
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }

        if (!sessionTracked) {
            val userId = auth.currentUser?.uid
            if (userId != null) {
                firestore.collection("users").document(userId)
                    .update("lastAppOpen", FieldValue.serverTimestamp())
                    .addOnSuccessListener {
                        sessionTracked = true
                    }
                    .addOnFailureListener {
                        // Document might not exist or network issue; fails silently
                    }
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        super.onStop(owner)
        // Dispatch idle reminder scheduling to IO
        appScope.launch(Dispatchers.IO) {
            try {
                notificationScheduler.scheduleIdleReminder()
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
        
        // Battery optimization: cancel active coroutines when backgrounded for 10+ mins
        backgroundTask = appScope.launch {
            delay(10L * 60 * 1000) // 10 minutes
            appScope.coroutineContext.cancelChildren()
        }
    }

    fun resetSession() {
        sessionTracked = false
    }
}
