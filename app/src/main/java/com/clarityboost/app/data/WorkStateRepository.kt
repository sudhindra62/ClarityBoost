package com.clarityboost.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

val Context.workStateDataStore by preferencesDataStore(name = "work_state_prefs")

@Singleton
class WorkStateRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun getWorkIdForJob(jobId: String): Flow<UUID?> {
        val key = stringPreferencesKey("work_id_$jobId")
        return context.workStateDataStore.data.map { prefs ->
            prefs[key]?.let { UUID.fromString(it) }
        }
    }

    suspend fun saveWorkIdForJob(jobId: String, workId: UUID) {
        val key = stringPreferencesKey("work_id_$jobId")
        context.workStateDataStore.edit { prefs ->
            prefs[key] = workId.toString()
        }
    }
}
