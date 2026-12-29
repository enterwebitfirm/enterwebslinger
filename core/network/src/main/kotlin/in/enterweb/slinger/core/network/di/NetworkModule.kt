package `in`.enterweb.slinger.core.network.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.enterweb.slinger.core.network.CompanionAgentClient
import `in`.enterweb.slinger.core.network.CompanionAgentClientImpl
import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.LocalNetworkGateImpl
import `in`.enterweb.slinger.core.network.TermuxEnvironmentDetector
import `in`.enterweb.slinger.core.network.TermuxEnvironmentDetectorImpl
import `in`.enterweb.slinger.core.network.TermuxRunCommandClient
import `in`.enterweb.slinger.core.network.TermuxRunCommandClientImpl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {

    @Binds
    @Singleton
    abstract fun bindLocalNetworkGate(impl: LocalNetworkGateImpl): LocalNetworkGate

    @Binds
    @Singleton
    abstract fun bindCompanionAgentClient(impl: CompanionAgentClientImpl): CompanionAgentClient

    @Binds
    @Singleton
    abstract fun bindTermuxEnvironmentDetector(impl: TermuxEnvironmentDetectorImpl): TermuxEnvironmentDetector

    @Binds
    @Singleton
    abstract fun bindTermuxRunCommandClient(impl: TermuxRunCommandClientImpl): TermuxRunCommandClient

    companion object {
        @Provides
        @Singleton
        @JvmStatic
        fun provideOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build()
        }
    }
}
