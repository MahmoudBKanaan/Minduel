package com.minduel.app

import android.content.Context
import com.minduel.api.generated.GetOperationalStatusApi
import com.minduel.core.database.MinduelDatabase
import com.minduel.core.database.MinduelDatabaseFactory
import com.minduel.core.datastore.MinduelPreferences
import com.minduel.core.media.BattleMediaClientFactory
import com.minduel.core.network.MinduelHttpClientFactory
import com.minduel.core.network.MinduelOnboardingBackend
import com.minduel.core.network.MinduelUserBackend
import com.minduel.core.network.NetworkSessionStore
import com.minduel.core.network.OperationalStatusApiFactory
import com.minduel.core.network.RefreshCredential
import com.minduel.core.network.RefreshedSession
import com.minduel.core.realtime.MinduelRealtimeClient
import com.minduel.core.security.LoginCredentialVault
import com.minduel.core.security.SessionTokens
import com.minduel.core.security.SessionVault
import com.minduel.feature.auth.ExternalCredentialAdapter
import com.minduel.feature.auth.LocalDeterministicCredentialAdapter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideRuntimeConfiguration(): LocalRuntimeConfiguration = LocalRuntimeConfiguration.fromBuildConfig()

    @Provides
    @Singleton
    fun providePreferences(
        @ApplicationContext context: Context,
    ): MinduelPreferences = MinduelPreferences(context)

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): MinduelDatabase = MinduelDatabaseFactory.create(context)

    @Provides
    @Singleton
    fun provideExternalCredentialAdapter(): ExternalCredentialAdapter =
        LocalDeterministicCredentialAdapter(BuildConfig.ENABLE_LOCAL_IDENTITY_PROVIDER)

    @Provides
    @Singleton
    fun provideHttpClient(
        configuration: LocalRuntimeConfiguration,
        sessionVault: SessionVault,
        preferences: MinduelPreferences,
    ): OkHttpClient =
        MinduelHttpClientFactory.create(
            baseUrl = configuration.apiBaseUrl.toString(),
            allowLocalCleartext = configuration.allowLocalCleartext,
            networkLoggingEnabled = configuration.networkLoggingEnabled,
            apiDnsOverride = configuration.apiDnsOverride,
            sessionStore =
                object : NetworkSessionStore {
                    override fun accessToken(): String? = sessionVault.accessToken()

                    override fun refreshCredential(): RefreshCredential? {
                        val stored = sessionVault.loadRefreshCredential() ?: return null
                        val deviceId = preferences.cachedAuthenticationDeviceId() ?: return null
                        return RefreshCredential(
                            refreshToken = stored.refreshToken,
                            sessionId = stored.sessionId,
                            deviceId = deviceId,
                        )
                    }

                    override fun replaceSession(session: RefreshedSession) {
                        sessionVault.replace(SessionTokens(session.accessToken, session.refreshToken, session.sessionId))
                    }

                    override fun clearSession() = sessionVault.clear()
                },
        )

    @Provides
    @Singleton
    fun provideOperationalStatusApi(
        configuration: LocalRuntimeConfiguration,
        httpClient: OkHttpClient,
    ): GetOperationalStatusApi =
        OperationalStatusApiFactory.create(
            baseUrl = configuration.apiBaseUrl.toString(),
            allowLocalCleartext = configuration.allowLocalCleartext,
            client = httpClient,
        )

    @Provides
    @Singleton
    fun provideOnboardingBackend(
        configuration: LocalRuntimeConfiguration,
        httpClient: OkHttpClient,
    ): MinduelOnboardingBackend =
        MinduelOnboardingBackend.create(
            baseUrl = configuration.apiBaseUrl.toString(),
            allowLocalCleartext = configuration.allowLocalCleartext,
            client = httpClient,
        )

    @Provides
    @Singleton
    fun provideUserBackend(
        configuration: LocalRuntimeConfiguration,
        httpClient: OkHttpClient,
    ): MinduelUserBackend =
        MinduelUserBackend.create(
            baseUrl = configuration.apiBaseUrl.toString(),
            allowLocalCleartext = configuration.allowLocalCleartext,
            client = httpClient,
        )

    @Provides
    @Singleton
    fun provideRealtimeClient(
        configuration: LocalRuntimeConfiguration,
        httpClient: OkHttpClient,
    ): MinduelRealtimeClient = MinduelRealtimeClient(httpClient, configuration.websocketUrl)

    @Provides
    @Singleton
    fun provideBattleMediaClientFactory(
        @ApplicationContext context: Context,
    ): BattleMediaClientFactory = BattleMediaClientFactory(context)

    @Provides
    @Singleton
    fun provideSessionVault(
        @ApplicationContext context: Context,
    ): SessionVault = SessionVault(context)

    @Provides
    @Singleton
    fun provideLoginCredentialVault(
        @ApplicationContext context: Context,
    ): LoginCredentialVault = LoginCredentialVault(context)
}
