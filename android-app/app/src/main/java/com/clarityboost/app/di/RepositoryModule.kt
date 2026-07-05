package com.clarityboost.app.di

import com.clarityboost.app.data.repository.AppConfigRepositoryImpl
import com.clarityboost.app.data.repository.AuthRepositoryImpl
import com.clarityboost.app.data.repository.ImageEnhancementRepositoryImpl
import com.clarityboost.app.data.repository.ProcessingHistoryRepositoryImpl
import com.clarityboost.app.data.repository.ReferralRepositoryImpl
import com.clarityboost.app.data.repository.UserRepositoryImpl
import com.clarityboost.app.domain.repository.AppConfigRepository
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.ImageEnhancementRepository
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.repository.ReferralRepository
import com.clarityboost.app.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

import com.clarityboost.app.domain.repository.SubscriptionRepository
import com.clarityboost.app.data.repository.SubscriptionRepositoryImpl

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSubscriptionRepository(
        subscriptionRepositoryImpl: SubscriptionRepositoryImpl
    ): SubscriptionRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        authRepositoryImpl: AuthRepositoryImpl
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(
        userRepositoryImpl: UserRepositoryImpl
    ): UserRepository
    
    @Binds
    @Singleton
    abstract fun bindImageEnhancementRepository(
        imageEnhancementRepositoryImpl: ImageEnhancementRepositoryImpl
    ): ImageEnhancementRepository

    @Binds
    @Singleton
    abstract fun bindProcessingHistoryRepository(
        processingHistoryRepositoryImpl: ProcessingHistoryRepositoryImpl
    ): ProcessingHistoryRepository

    @Binds
    @Singleton
    abstract fun bindAppConfigRepository(
        appConfigRepositoryImpl: AppConfigRepositoryImpl
    ): AppConfigRepository

    @Binds
    @Singleton
    abstract fun bindReferralRepository(
        referralRepositoryImpl: ReferralRepositoryImpl
    ): ReferralRepository
}
