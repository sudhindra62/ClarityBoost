package com.clarityboost.app.domain.repository

import com.clarityboost.app.data.model.AppConfig
import kotlinx.coroutines.flow.Flow

interface AppConfigRepository {
    fun getAppConfig(): Flow<AppConfig>
    fun isMaintenanceMode(): Flow<Boolean>
    fun getMaxFileSizeMb(isPremium: Boolean): Flow<Int>
}
