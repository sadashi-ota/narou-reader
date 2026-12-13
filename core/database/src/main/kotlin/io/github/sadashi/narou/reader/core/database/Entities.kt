package io.github.sadashi.narou.reader.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.github.sadashi.narou.reader.core.model.NovelType

@Entity(tableName = "novels")
data class NovelEntity(
    @PrimaryKey
    val ncode: String,
    val title: String,
    val author: String,
    val genre: String,
    val novelType: NovelType,
    val lastUpdatedAt: String,
    val isCompleted: Boolean,
    val synopsis: String,
    val globalPoint: Int,
    val episodeCount: Int,
    val bookmarkedAt: Long,
    val lastViewedAt: Long = 0L,
)

@Entity(
    tableName = "downloaded_episodes",
    primaryKeys = ["ncode", "episodeNumber"],
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["ncode"],
            childColumns = ["ncode"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["ncode"])],
)
data class DownloadedEpisodeEntity(
    val ncode: String,
    val episodeNumber: Int,
    val title: String,
    val chapterTitle: String?,
    val bodyLines: String,
    val prefaceLines: String,
    val afterwordLines: String,
    val lastUpdatedAt: String,
    val downloadedAt: Long,
)

@Entity(
    tableName = "reading_bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["ncode"],
            childColumns = ["ncode"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ReadingBookmarkEntity(
    @PrimaryKey
    val ncode: String,
    val episodeNumber: Int,
    val paragraphIndex: Int,
    val charOffset: Int,
    val updatedAt: Long,
)

class NarouTypeConverters {
    @TypeConverter
    fun fromNovelType(type: NovelType): String = type.name

    @TypeConverter
    fun toNovelType(raw: String): NovelType =
        NovelType.entries.firstOrNull { it.name == raw } ?: NovelType.SERIALIZED
}
