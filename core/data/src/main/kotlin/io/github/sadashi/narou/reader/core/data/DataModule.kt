package io.github.sadashi.narou.reader.core.data

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.sadashi.narou.reader.core.common.ApplicationScope
import io.github.sadashi.narou.reader.core.common.DispatcherProvider
import io.github.sadashi.narou.reader.core.common.NetworkMonitor
import io.github.sadashi.narou.reader.core.common.OfflineModeProvider
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import io.github.sadashi.narou.reader.usecase.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindDispatcherProvider(impl: DefaultDispatcherProvider): DispatcherProvider

    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(impl: ConnectivityNetworkMonitor): NetworkMonitor

    @Binds
    @Singleton
    abstract fun bindOfflineModeProvider(impl: DataStoreOfflineModeProvider): OfflineModeProvider

    @Binds
    @Singleton
    abstract fun bindNovelRepository(impl: NovelRepositoryImpl): NovelRepository

    @Binds
    @Singleton
    abstract fun bindBookmarkRepository(impl: BookmarkRepositoryImpl): BookmarkRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    companion object {
        @Provides
        @Singleton
        @ApplicationScope
        fun provideApplicationScope(dispatcherProvider: DispatcherProvider): CoroutineScope =
            CoroutineScope(SupervisorJob() + dispatcherProvider.io)
    }
}
