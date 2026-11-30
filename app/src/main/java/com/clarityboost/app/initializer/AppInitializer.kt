@file:SuppressLint("EnsureInitializerMetadata")
package com.clarityboost.app.initializer

import android.annotation.SuppressLint
import android.content.Context
import androidx.startup.Initializer
import timber.log.Timber
import com.clarityboost.app.BuildConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.google.android.gms.ads.MobileAds
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings

class FirebaseAppInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            try {
                com.google.firebase.FirebaseApp.initializeApp(context)
            } catch (e: Exception) {
                Timber.e(e, "Firebase initialization failed")
            }
        }
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}

class TimberInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(com.clarityboost.app.error.CrashlyticsTree())
        }
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = listOf(FirebaseAppInitializer::class.java)
}

class CrashlyticsInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = listOf(TimberInitializer::class.java, FirebaseAppInitializer::class.java)
}

class AnalyticsInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(!BuildConfig.DEBUG)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = listOf(CrashlyticsInitializer::class.java, FirebaseAppInitializer::class.java)
}

@Suppress("EnsureInitializerMetadata")
class AdMobInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        // Initialization is handled by AdManager/AdMonetizationManager to prevent concurrent initialization ANRs.
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}

@Suppress("EnsureInitializerMetadata")
class RemoteConfigInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val remoteConfig = FirebaseRemoteConfig.getInstance()
                val configSettings = FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 3600 else 43200)
                    .build()
                remoteConfig.setConfigSettingsAsync(configSettings)
                remoteConfig.fetchAndActivate()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = listOf(AnalyticsInitializer::class.java, FirebaseAppInitializer::class.java)
}
