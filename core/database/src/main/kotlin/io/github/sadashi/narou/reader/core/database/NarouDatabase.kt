package io.github.sadashi.narou.reader.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        NovelEntity::class,
        DownloadedEpisodeEntity::class,
        ReadingBookmarkEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(NarouTypeConverters::class)
abstract class NarouDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun downloadedEpisodeDao(): DownloadedEpisodeDao
    abstract fun readingBookmarkDao(): ReadingBookmarkDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_bookmarks` (
                        `ncode` TEXT NOT NULL,
                        `episodeNumber` INTEGER NOT NULL,
                        `paragraphIndex` INTEGER NOT NULL,
                        `charOffset` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`ncode`),
                        FOREIGN KEY(`ncode`) REFERENCES `novels`(`ncode`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
            }
        }
    }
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
    )
        .addMigrations(NarouDatabase.MIGRATION_1_2)
        .build()

    @Provides
    fun provideNovelDao(database: NarouDatabase): NovelDao = database.novelDao()

    @Provides
    fun provideDownloadedEpisodeDao(database: NarouDatabase): DownloadedEpisodeDao =
        database.downloadedEpisodeDao()

    @Provides
    fun provideReadingBookmarkDao(database: NarouDatabase): ReadingBookmarkDao =
        database.readingBookmarkDao()
}
