package com.clarityboost.app.engagement

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DailyStreakManager @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    suspend fun checkAndUpdateStreak(): StreakMilestone? {
        val uid = auth.currentUser?.uid ?: return null
        var milestoneReached: StreakMilestone? = null

        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val userRef = firestore.collection("users").document(uid)
                val docInfo = userRef.get().await()

            val lastStreakDate = docInfo.getTimestamp("lastStreakDate")?.toDate()
            var currentStreak = docInfo.getLong("currentStreak")?.toInt() ?: 0
            val longestStreak = docInfo.getLong("longestStreak")?.toInt() ?: 0

            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            
            val yesterdayStart = Calendar.getInstance().apply {
                time = todayStart.time
                add(Calendar.DAY_OF_YEAR, -1)
            }

            var needsUpdate = false
            
            if (lastStreakDate == null) {
                currentStreak = 1
                needsUpdate = true
            } else {
                val lastDateCal = Calendar.getInstance().apply { time = lastStreakDate }
                if (lastDateCal.before(yesterdayStart)) {
                    // Missed a day
                    currentStreak = 1
                    needsUpdate = true
                } else if (!lastDateCal.after(yesterdayStart) || 
                          (lastDateCal.after(yesterdayStart) && lastDateCal.before(todayStart))) {
                    // Last open was yesterday
                    currentStreak += 1
                    needsUpdate = true
                } else {
                    // Last open was today, no change
                }
            }

            if (needsUpdate) {
                val newLongestStreak = maxOf(currentStreak, longestStreak)
                val updates = mutableMapOf<String, Any>(
                    "currentStreak" to currentStreak,
                    "longestStreak" to newLongestStreak,
                    "lastStreakDate" to FieldValue.serverTimestamp()
                )

                // Check milestone
                var bonusCredits = 0L
                when (currentStreak) {
                    3 -> bonusCredits = 3L
                    7 -> bonusCredits = 10L
                    30 -> bonusCredits = 50L
                }

                if (bonusCredits > 0) {
                    updates["dailyCredits"] = FieldValue.increment(bonusCredits)
                    milestoneReached = StreakMilestone(currentStreak, bonusCredits.toInt())
                }

                userRef.update(updates).await()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        }

        return milestoneReached
    }
}

data class StreakMilestone(val days: Int, val bonusCredits: Int)
