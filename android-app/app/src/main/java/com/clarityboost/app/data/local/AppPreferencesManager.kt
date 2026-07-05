package com.clarityboost.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.clarityboost.app.utils.Constants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

private val Context.corePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = Constants.PREFS_NAME)

@Singleton
class AppPreferencesManager @Inject constructor(@ApplicationContext private val context: Context) {
    val dataStore: DataStore<Preferences> get() = context.corePreferencesDataStore

    companion object {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")
        val FCM_TOKEN_TIMESTAMP = longPreferencesKey("fcm_token_timestamp")
        val NOTIFICATION_PROMPTS_COUNT = intPreferencesKey("notification_prompts_count")
    }

    fun getNotificationPromptsCount(): Flow<Int?> {
        return dataStore.data.map { preferences ->
            preferences[NOTIFICATION_PROMPTS_COUNT]
        }
    }

    suspend fun setNotificationPromptsCount(count: Int) {
        dataStore.edit { preferences ->
            preferences[NOTIFICATION_PROMPTS_COUNT] = count
        }
    }

    fun hasCompletedOnboarding(): Flow<Boolean> {
        return dataStore.data.map { preferences ->
            preferences[ONBOARDING_COMPLETED] ?: false
        }
    }

    suspend fun saveOnboardingCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[ONBOARDING_COMPLETED] = completed
        }
    }

    fun getFcmToken(): Flow<String?> {
        return dataStore.data.map { preferences ->
            preferences[FCM_TOKEN]
        }
    }

    suspend fun saveFcmToken(token: String) {
        dataStore.edit { preferences ->
            preferences[FCM_TOKEN] = token
        }
    }

    suspend fun clearFcmToken() {
        dataStore.edit { preferences ->
            preferences.remove(FCM_TOKEN)
            preferences.remove(FCM_TOKEN_TIMESTAMP)
        }
    }

    fun getFcmTokenTimestamp(): Flow<Long?> {
        return dataStore.data.map { preferences ->
            preferences[FCM_TOKEN_TIMESTAMP]
        }
    }

    suspend fun saveFcmTokenTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[FCM_TOKEN_TIMESTAMP] = timestamp
        }
    }
}
