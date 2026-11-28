package io.github.sadashi.narou.reader.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [NovelEntity::class, DownloadedEpisodeEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(NarouTypeConverters::class)
abstract class NarouDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun downloadedEpisodeDao(): DownloadedEpisodeDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideNarouDatabase(
        @ApplicationContext context: Context,
    ): NarouDatabase = Room.databaseBuilder(
        context,
        NarouDatabase::class.java,
        "narou_reader.db",
    ).build()

    @Provides
    fun provideNovelDao(database: NarouDatabase): NovelDao = database.novelDao()

    @Provides
    fun provideDownloadedEpisodeDao(database: NarouDatabase): DownloadedEpisodeDao =
        database.downloadedEpisodeDao()
}
