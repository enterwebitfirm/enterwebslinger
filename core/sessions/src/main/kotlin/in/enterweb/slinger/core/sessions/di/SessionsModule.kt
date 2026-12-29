package `in`.enterweb.slinger.core.sessions.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistryImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SessionsModule {

    @Binds
    @Singleton
    abstract fun bindActiveSessionRegistry(impl: ActiveSessionRegistryImpl): ActiveSessionRegistry
}
