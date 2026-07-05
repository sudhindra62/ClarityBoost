package com.clarityboost.app.di

import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.functions.FirebaseFunctions
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(@ApplicationContext context: Context): FirebaseAuth {
        initFirebase(context)
        return try { FirebaseAuth.getInstance() } catch(e: Throwable) { FirebaseAuth.getInstance() }
    }

    @Provides
    @Singleton
    fun provideFirebaseFirestore(@ApplicationContext context: Context): FirebaseFirestore {
        initFirebase(context)
        return FirebaseFirestore.getInstance()
    }

    @Provides
    @Singleton
    fun provideFirebaseStorage(@ApplicationContext context: Context): FirebaseStorage {
        initFirebase(context)
        return FirebaseStorage.getInstance()
    }

    @Provides
    @Singleton
    fun provideFirebaseAnalytics(@ApplicationContext context: Context): FirebaseAnalytics {
        initFirebase(context)
        return FirebaseAnalytics.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideFirebaseFunctions(@ApplicationContext context: Context): FirebaseFunctions {
        initFirebase(context)
        return FirebaseFunctions.getInstance()
    }

    @Provides
    @Singleton
    fun provideFirebasePerformance(@ApplicationContext context: Context): com.google.firebase.perf.FirebasePerformance {
        initFirebase(context)
        return com.google.firebase.perf.FirebasePerformance.getInstance()
    }

    @Provides
    @Singleton
    fun provideFirebaseRemoteConfig(@ApplicationContext context: Context): com.google.firebase.remoteconfig.FirebaseRemoteConfig {
        initFirebase(context)
        return com.google.firebase.remoteconfig.FirebaseRemoteConfig.getInstance()
    }

    private fun initFirebase(context: Context) {
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            try {
                com.google.firebase.FirebaseApp.initializeApp(context)
            } catch (e: Exception) {
               // Log error or ignore since FirebaseInitProvider typically handles this
            }
        }
    }
}
