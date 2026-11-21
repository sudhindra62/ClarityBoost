package com.clarityboost.app.domain.usecase

import com.clarityboost.app.data.model.AppConfig
import com.clarityboost.app.domain.repository.AppConfigRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class CheckAppConfigUseCase @Inject constructor(
    private val appConfigRepository: AppConfigRepository
) {
    operator fun invoke(): Flow<AppConfig> {
        return appConfigRepository.getAppConfig()
    }
}
