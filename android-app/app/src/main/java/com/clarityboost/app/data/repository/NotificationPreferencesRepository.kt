package com.clarityboost.app.data.repository

import com.clarityboost.app.domain.model.NotificationPreferences
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationPreferencesRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    fun getPreferences(userId: String): Flow<NotificationPreferences> = callbackFlow {
        val listener = firestore.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                
                if (snapshot != null && snapshot.exists()) {
                    val prefs = NotificationPreferences(
                        notifEnhancementComplete = snapshot.getBoolean("notifEnhancementComplete") ?: true,
                        notifEnhancementFailed = snapshot.getBoolean("notifEnhancementFailed") ?: true,
                        notifCreditsLow = snapshot.getBoolean("notifCreditsLow") ?: true,
                        notifCreditsReset = snapshot.getBoolean("notifCreditsReset") ?: false,
                        notifSubscriptionAlerts = snapshot.getBoolean("notifSubscriptionAlerts") ?: true,
                        notifPromotions = snapshot.getBoolean("notifPromotions") ?: false,
                        notifQuietHoursEnabled = snapshot.getBoolean("notifQuietHoursEnabled") ?: false,
                        notifQuietHoursStart = snapshot.getLong("notifQuietHoursStart")?.toInt() ?: 22,
                        notifQuietHoursEnd = snapshot.getLong("notifQuietHoursEnd")?.toInt() ?: 8
                    )
                    trySend(prefs)
                } else {
                    trySend(NotificationPreferences())
                }
            }
        awaitClose { listener.remove() }
    }

    suspend fun getPreferencesSync(userId: String): NotificationPreferences {
        return try {
            val snapshot = firestore.collection("users").document(userId).get(com.google.firebase.firestore.Source.CACHE).await()
            if (snapshot.exists()) {
                NotificationPreferences(
                    notifEnhancementComplete = snapshot.getBoolean("notifEnhancementComplete") ?: true,
                    notifEnhancementFailed = snapshot.getBoolean("notifEnhancementFailed") ?: true,
                    notifCreditsLow = snapshot.getBoolean("notifCreditsLow") ?: true,
                    notifCreditsReset = snapshot.getBoolean("notifCreditsReset") ?: false,
                    notifSubscriptionAlerts = snapshot.getBoolean("notifSubscriptionAlerts") ?: true,
                    notifPromotions = snapshot.getBoolean("notifPromotions") ?: false,
                    notifQuietHoursEnabled = snapshot.getBoolean("notifQuietHoursEnabled") ?: false,
                    notifQuietHoursStart = snapshot.getLong("notifQuietHoursStart")?.toInt() ?: 22,
                    notifQuietHoursEnd = snapshot.getLong("notifQuietHoursEnd")?.toInt() ?: 8
                )
            } else {
                NotificationPreferences()
            }
        } catch (e: Exception) {
            NotificationPreferences()
        }
    }

    suspend fun updatePreference(userId: String, key: String, value: Any): Result<Unit> {
        return try {
            firestore.collection("users").document(userId)
                .update(key, value)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            try {
                // If document does not exist, create it via merge/set if necessary, 
                // but usually it exists. Let's try set with merge.
                firestore.collection("users").document(userId)
                    .set(mapOf(key to value), com.google.firebase.firestore.SetOptions.merge())
                    .await()
                Result.success(Unit)
            } catch (e2: Exception) {
                Result.failure(e2)
            }
        }
    }

    suspend fun updateQuietHours(userId: String, start: Int, end: Int): Result<Unit> {
        return try {
            firestore.collection("users").document(userId)
                .update(
                    mapOf(
                        "notifQuietHoursStart" to start,
                        "notifQuietHoursEnd" to end
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isQuietHoursActive(prefs: NotificationPreferences, calendar: Calendar = Calendar.getInstance()): Boolean {
        if (!prefs.notifQuietHoursEnabled) return false
        
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        
        return if (prefs.notifQuietHoursStart <= prefs.notifQuietHoursEnd) {
            currentHour in prefs.notifQuietHoursStart until prefs.notifQuietHoursEnd
        } else {
            currentHour >= prefs.notifQuietHoursStart || currentHour < prefs.notifQuietHoursEnd
        }
    }
}
