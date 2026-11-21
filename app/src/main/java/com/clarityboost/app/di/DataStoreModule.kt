package com.clarityboost.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStore
import androidx.datastore.preferences.core.Preferences
import com.clarityboost.app.data.local.AppPreferencesManager
import com.clarityboost.app.data.datastore.AppConfigProto
import com.clarityboost.app.data.datastore.AppConfigSerializer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

val Context.appConfigDataStore: DataStore<AppConfigProto> by dataStore(
    fileName = "app_config.pb",
    serializer = AppConfigSerializer
)

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(dataStoreManager: AppPreferencesManager): DataStore<Preferences> {
        return dataStoreManager.dataStore
    }

    @Provides
    @Singleton
    fun provideAppConfigDataStore(@ApplicationContext context: Context): DataStore<AppConfigProto> {
        return context.appConfigDataStore
    }
}
