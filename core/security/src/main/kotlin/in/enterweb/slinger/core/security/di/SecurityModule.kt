package `in`.enterweb.slinger.core.security.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.enterweb.slinger.core.security.AuthSessionManager
import `in`.enterweb.slinger.core.security.AuthSessionManagerImpl
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.CredentialVaultImpl
import `in`.enterweb.slinger.core.security.PiiRedactionProxy
import `in`.enterweb.slinger.core.security.PiiRedactionProxyImpl
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateControllerImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {

    @Binds
    @Singleton
    abstract fun bindCredentialVault(impl: CredentialVaultImpl): CredentialVault

    @Binds
    @Singleton
    abstract fun bindPiiRedactionProxy(impl: PiiRedactionProxyImpl): PiiRedactionProxy

    @Binds
    @Singleton
    abstract fun bindAuthSessionManager(impl: AuthSessionManagerImpl): AuthSessionManager

    @Binds
    @Singleton
    abstract fun bindWriteGateController(impl: WriteGateControllerImpl): WriteGateController
}
