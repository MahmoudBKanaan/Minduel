package com.minduel.app

import android.content.Context
import com.minduel.api.generated.GetOperationalStatusApi
import com.minduel.core.datastore.MinduelPreferences
import com.minduel.core.network.OperationalStatusApiFactory
import com.minduel.core.network.MinduelOnboardingBackend
import com.minduel.core.network.MinduelUserBackend
import com.minduel.core.security.SessionVault
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun providePreferences(@ApplicationContext context: Context): MinduelPreferences = MinduelPreferences(context)

    @Provides
    @Singleton
    fun provideOperationalStatusApi(): GetOperationalStatusApi = OperationalStatusApiFactory.create(
        baseUrl = BuildConfig.API_BASE_URL,
        allowLocalCleartext = BuildConfig.ALLOW_LOCAL_CLEARTEXT,
    )

    @Provides
    @Singleton
    fun provideOnboardingBackend(): MinduelOnboardingBackend = MinduelOnboardingBackend.create(
        baseUrl = BuildConfig.API_BASE_URL,
        allowLocalCleartext = BuildConfig.ALLOW_LOCAL_CLEARTEXT,
    )

    @Provides
    @Singleton
    fun provideUserBackend(): MinduelUserBackend = MinduelUserBackend.create(
        baseUrl = BuildConfig.API_BASE_URL,
        allowLocalCleartext = BuildConfig.ALLOW_LOCAL_CLEARTEXT,
    )

    @Provides
    @Singleton
    fun provideSessionVault(@ApplicationContext context: Context): SessionVault = SessionVault(context)
}
