package com.clarityboost.app.data.repository

import com.clarityboost.app.data.model.AppConfig
import com.clarityboost.app.domain.repository.AppConfigRepository
import com.clarityboost.app.remoteconfig.RemoteConfigManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AppConfigRepositoryImpl @Inject constructor(
    private val remoteConfigManager: RemoteConfigManager
) : AppConfigRepository {

    override fun getAppConfig(): Flow<AppConfig> {
        return remoteConfigManager.observeConfig().map { rc ->
            val config = rc ?: remoteConfigManager.currentConfig
            AppConfig(
                configId = "global_config",
                freeUserDailyCredits = config.freeUserDailyCredits,
                premiumUserDailyCredits = 100,
                maxFileSizeMbFree = config.maxFileSizeMbFree.toInt(),
                maxFileSizeMbPremium = config.maxFileSizeMbPremium.toInt(),
                maxVideoLengthSecFree = 15,
                maxVideoLengthSecPremium = 60,
                maintenanceMode = config.maintenanceMessage.isNotEmpty(),
                minimumAppVersion = "1.0.0"
            )
        }
    }

    override fun isMaintenanceMode(): Flow<Boolean> {
        return getAppConfig().map { it.maintenanceMode }
    }

    override fun getMaxFileSizeMb(isPremium: Boolean): Flow<Int> {
        return getAppConfig().map { if (isPremium) it.maxFileSizeMbPremium else it.maxFileSizeMbFree }
    }
}
