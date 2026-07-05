package com.clarityboost.app.remoteconfig

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FeatureFlagManager @Inject constructor(
    private val remoteConfigManager: RemoteConfigManager
) {
    fun isVideoEnhancementEnabled(): Boolean {
        return remoteConfigManager.currentConfig.enableVideoEnhancement
    }

    fun isColorizeEnabled(): Boolean {
        return remoteConfigManager.currentConfig.enableColorizeFeature
    }

    fun isReferralEnabled(): Boolean {
        return remoteConfigManager.currentConfig.showReferralFeature
    }

    fun isMaintenanceModeActive(): Boolean {
        return remoteConfigManager.currentConfig.maintenanceMessage.isNotEmpty()
    }

    fun getMaintenanceMessage(): String {
        return remoteConfigManager.currentConfig.maintenanceMessage
    }
}
