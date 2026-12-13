package io.github.sadashi.narou.reader.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.sadashi.narou.reader.core.model.ReadingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "narou_reader_settings",
)

interface UserPreferencesDataSource {
    val readingMode: Flow<ReadingMode>
    suspend fun setReadingMode(mode: ReadingMode)
    val isOfflineMode: Flow<Boolean>
    suspend fun setOfflineMode(enabled: Boolean)
}

@Singleton
class DataStoreUserPreferencesDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesDataSource {

    override val readingMode: Flow<ReadingMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_READING_MODE]
        ReadingMode.entries.firstOrNull { it.name == raw } ?: ReadingMode.HORIZONTAL
    }

    override suspend fun setReadingMode(mode: ReadingMode) {
        dataStore.edit { prefs ->
            prefs[KEY_READING_MODE] = mode.name
        }
    }

    override val isOfflineMode: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_OFFLINE_MODE] ?: false
    }

    override suspend fun setOfflineMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_OFFLINE_MODE] = enabled
        }
    }

    private companion object {
        val KEY_READING_MODE = stringPreferencesKey("reading_mode")
        val KEY_OFFLINE_MODE = booleanPreferencesKey("offline_mode")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.settingsDataStore

    @Provides
    @Singleton
    fun provideUserPreferencesDataSource(
        impl: DataStoreUserPreferencesDataSource,
    ): UserPreferencesDataSource = impl
}
