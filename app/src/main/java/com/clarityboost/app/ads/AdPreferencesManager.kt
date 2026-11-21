package com.clarityboost.app.ads

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.adPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "ad_preferences")

@Singleton
class AdPreferencesManager @Inject constructor(@ApplicationContext private val context: Context) {
    private val dataStore: DataStore<Preferences> get() = context.adPreferencesDataStore

    companion object {
        val LAST_APP_OPEN_TIME = longPreferencesKey("last_app_open_time")
        val LAST_INTERSTITIAL_TIME = longPreferencesKey("last_interstitial_time")
        val LAST_ANY_FULLSCREEN_AD_TIME = longPreferencesKey("last_any_fullscreen_ad_time")
        val SESSION_ENHANCEMENT_COUNT = intPreferencesKey("session_enhancement_count")
    }

    suspend fun getLastAppOpenTime(): Long = dataStore.data.map { it[LAST_APP_OPEN_TIME] ?: 0L }.first()
    
    suspend fun setLastAppOpenTime(time: Long) {
        dataStore.edit { it[LAST_APP_OPEN_TIME] = time }
    }

    suspend fun getLastInterstitialTime(): Long = dataStore.data.map { it[LAST_INTERSTITIAL_TIME] ?: 0L }.first()
    
    suspend fun setLastInterstitialTime(time: Long) {
        dataStore.edit { it[LAST_INTERSTITIAL_TIME] = time }
    }

    suspend fun getLastFullscreenAdTime(): Long = dataStore.data.map { it[LAST_ANY_FULLSCREEN_AD_TIME] ?: 0L }.first()
    
    suspend fun setLastFullscreenAdTime(time: Long) {
        dataStore.edit { it[LAST_ANY_FULLSCREEN_AD_TIME] = time }
    }

    suspend fun getEnhancementCount(): Int = dataStore.data.map { it[SESSION_ENHANCEMENT_COUNT] ?: 0 }.first()
    
    suspend fun incrementEnhancementCount(): Int {
        var newCount = 0
        dataStore.edit { 
            val current = it[SESSION_ENHANCEMENT_COUNT] ?: 0
            newCount = current + 1
            it[SESSION_ENHANCEMENT_COUNT] = newCount
        }
        return newCount
    }
}
