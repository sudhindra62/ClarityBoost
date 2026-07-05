package com.clarityboost.app.notification

import com.clarityboost.app.data.local.AppPreferencesManager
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

    suspend fun getFcmToken(): String? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                FirebaseMessaging.getInstance().token.await()
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun refreshAndSaveToken(userId: String): Boolean {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                // Save to Firestore
                firestore.collection("users").document(userId).update("fcmToken", token).await()
                // Save to DataStore
                dataStoreManager.saveFcmToken(token)
                dataStoreManager.saveFcmTokenTimestamp(System.currentTimeMillis())
                true
            } catch (e: Exception) {
                // Attempt to save to datastore anyway and catch failure gracefully
                try {
                    val token = FirebaseMessaging.getInstance().token.await()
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
                e.printStackTrace()
            }
        }
    }

    suspend fun deleteToken(): Boolean {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                FirebaseMessaging.getInstance().deleteToken().await()
                dataStoreManager.clearFcmToken()
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
