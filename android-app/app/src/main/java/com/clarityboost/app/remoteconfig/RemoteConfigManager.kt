package com.clarityboost.app.remoteconfig

import android.util.Log
import com.clarityboost.app.error.AppLogger
import com.clarityboost.app.BuildConfig
import com.clarityboost.app.R
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteConfigManager @Inject constructor(
    val firebaseRemoteConfig: FirebaseRemoteConfig
) {
    private val _configFlow = MutableStateFlow<RemoteConfig?>(null)

    init {
        val minFetchInterval: Long = if (BuildConfig.DEBUG) {
            0 // Fetch immediately in debug mode
        } else {
            3600 // Fetch every 1 hour in production
        }

        val configSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(minFetchInterval)
            .build()

        firebaseRemoteConfig.setConfigSettingsAsync(configSettings)
        firebaseRemoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)

        fetchAndActivate()
    }

    private fun fetchAndActivate() {
        firebaseRemoteConfig.fetchAndActivate()
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val updated = task.result
                    AppLogger.d("RemoteConfigManager", "Config params updated: $updated")
                } else {
                    AppLogger.d("RemoteConfigManager", "Fetch failed")
                }
                _configFlow.value = RemoteConfig.fromFirebase(firebaseRemoteConfig)
            }
    }

    fun observeConfig(): Flow<RemoteConfig?> = _configFlow.asStateFlow()

    fun getValue(key: String): String {
        return firebaseRemoteConfig.getString(key)
    }

    val currentConfig: RemoteConfig
        get() = _configFlow.value ?: RemoteConfig.fromFirebase(firebaseRemoteConfig)
}
