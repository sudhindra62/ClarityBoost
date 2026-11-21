package com.clarityboost.app.notification

import com.clarityboost.app.data.local.AppPreferencesManager
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.TimeUnit

@Singleton
class FcmTokenManager @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val dataStoreManager: AppPreferencesManager
) {
    internal var firebaseMessagingOverride: FirebaseMessaging? = null

    private val messaging: FirebaseMessaging
        get() = firebaseMessagingOverride ?: FirebaseMessaging.getInstance()

    suspend fun getFcmToken(): String? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                messaging.token.await()
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun refreshAndSaveToken(userId: String): Boolean {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val token = messaging.token.await()
                // Save to Firestore: update primary fcmToken and arrayUnion into fcmTokens
                firestore.collection("users").document(userId).update(
                    mapOf(
                        "fcmToken" to token,
                        "fcmTokens" to FieldValue.arrayUnion(token)
                    )
                ).await()
                // Save to DataStore
                dataStoreManager.saveFcmToken(token)
                dataStoreManager.saveFcmTokenTimestamp(System.currentTimeMillis())
                true
            } catch (e: Exception) {
                // Attempt to save to datastore anyway and catch failure gracefully
                try {
                    val token = messaging.token.await()
                    dataStoreManager.saveFcmToken(token)
                    dataStoreManager.saveFcmTokenTimestamp(System.currentTimeMillis())
                } catch (ignored: Exception) {}
                false
            }
        }
    }

    suspend fun checkAndRefreshIfStale(userId: String) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val lastUpdate = dataStoreManager.getFcmTokenTimestamp().firstOrNull() ?: 0L
                val now = System.currentTimeMillis()
                val daysPassed = TimeUnit.MILLISECONDS.toDays(now - lastUpdate)
                if (daysPassed >= 7) {
                    refreshAndSaveToken(userId)
                }
            } catch (e: Exception) {
                // Ignore token refresh error when offline or configuration unavailable
            }
        }
    }

    suspend fun deleteToken(userId: String? = null): Boolean {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val token = dataStoreManager.getFcmToken().firstOrNull()
                if (userId != null && token != null) {
                    try {
                        firestore.collection("users").document(userId).update(
                            mapOf(
                                "fcmTokens" to FieldValue.arrayRemove(token)
                            )
                        ).await()
                    } catch (ignored: Exception) {}
                }
                messaging.deleteToken().await()
                dataStoreManager.clearFcmToken()
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
