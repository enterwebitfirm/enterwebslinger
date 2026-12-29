package `in`.enterweb.slinger.core.designsystem.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import `in`.enterweb.slinger.core.designsystem.theme.ThemePreferencesManager
import `in`.enterweb.slinger.core.designsystem.theme.ThemePreferencesRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ThemeModule {

    @Binds
    @Singleton
    abstract fun bindThemePreferencesRepository(
        impl: ThemePreferencesManager
    ): ThemePreferencesRepository
}
