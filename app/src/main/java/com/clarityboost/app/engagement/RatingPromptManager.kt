package com.clarityboost.app.engagement

import android.app.Activity
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.clarityboost.app.data.local.AppPreferencesManager
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RatingPromptManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStoreManager: AppPreferencesManager,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {

    private val dataStore = dataStoreManager.dataStore
    private val LAST_RATING_PROMPT_MILS = longPreferencesKey("last_rating_prompt_mils")
    private val FIRST_INSTALL_TIME_MILS = longPreferencesKey("first_install_time_mils")

    suspend fun maybeShowRatingPrompt(activity: Activity) {
        val uid = auth.currentUser?.uid ?: return

        try {
            // Check DataStore for last prompt time and first install time
            val prefs = dataStore.data.first()
            
            var firstInstallTime = prefs[FIRST_INSTALL_TIME_MILS]
            if (firstInstallTime == null) {
                firstInstallTime = System.currentTimeMillis()
                dataStore.edit { it[FIRST_INSTALL_TIME_MILS] = firstInstallTime }
            }

            val lastPromptTime = prefs[LAST_RATING_PROMPT_MILS] ?: 0L
            val now = System.currentTimeMillis()
            
            // App has been installed for at least 3 days
            val isInstalledLongEnough = (now - firstInstallTime!!) >= TimeUnit.DAYS.toMillis(3)
            
            // Rating has not been shown in the last 30 days
            val isNotShownRecently = (now - lastPromptTime) >= TimeUnit.DAYS.toMillis(30)
            
            if (!isInstalledLongEnough || !isNotShownRecently) {
                return
            }

            // User has completed 5 or more enhancements
            val userRef = firestore.collection("users").document(uid)
            val docInfo = withContext(Dispatchers.IO) { Tasks.await(userRef.get()) }
            val totalEnhancements = docInfo.getLong("totalEnhancements") ?: 0L

            if (totalEnhancements >= 5) {
                // Never show during active processing
                val workManager = androidx.work.WorkManager.getInstance(context)
                val enhancementWorkInfos = withContext(Dispatchers.IO) { workManager.getWorkInfosByTag("com.clarityboost.app.worker.ImageEnhancementWorker").get() }
                val isProcessing = enhancementWorkInfos.any { it.state == androidx.work.WorkInfo.State.RUNNING || it.state == androidx.work.WorkInfo.State.ENQUEUED }
                
                if (!isProcessing) {
                    showInAppReview(activity)
                }
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showInAppReview(activity: Activity) {
        try {
            val reviewManager = ReviewManagerFactory.create(activity)
            val request = reviewManager.requestReviewFlow()
            request.addOnCompleteListener { task ->
                try {
                    if (task.isSuccessful) {
                        val reviewInfo = task.result
                        val flow = reviewManager.launchReviewFlow(activity, reviewInfo)
                        flow.addOnCompleteListener { _ ->
                            // Flow finished, record the time
                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                try {
                                    dataStore.edit { it[LAST_RATING_PROMPT_MILS] = System.currentTimeMillis() }
                                } catch (e: Throwable) {}
                            }
                        }
                    } else {
                        // There was some problem, log or handle the error code.
                        task.exception?.printStackTrace()
                    }
                } catch (e: Throwable) {
                    // Safe catch
                }
            }
        } catch (e: Throwable) {
            // Ignore in environments without Play Services
        }
    }
}
