package io.github.sadashi.narou.reader.core.data

import io.github.sadashi.narou.reader.core.common.NcodeNormalizer
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeDao
import io.github.sadashi.narou.reader.core.database.NovelDao
import io.github.sadashi.narou.reader.core.database.NovelEntity
import io.github.sadashi.narou.reader.core.database.ReadingBookmarkDao
import io.github.sadashi.narou.reader.core.database.ReadingBookmarkEntity
import io.github.sadashi.narou.reader.core.datastore.UserPreferencesDataSource
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import io.github.sadashi.narou.reader.usecase.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookmarkRepositoryImpl @Inject constructor(
    private val novelDao: NovelDao,
    private val episodeDao: DownloadedEpisodeDao,
    private val readingBookmarkDao: ReadingBookmarkDao,
) : BookmarkRepository {

    override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> =
        novelDao.observeAllNovels().map { entities ->
            entities.map { it.toSummary() }
        }

    override fun observeIsBookmarked(ncode: String): Flow<Boolean> =
        novelDao.observeNovel(NcodeNormalizer.normalize(ncode)).map { it != null }

    override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> =
        episodeDao.observeEpisodes(NcodeNormalizer.normalize(ncode)).map { list ->
            list.map { it.episodeNumber }.toSet()
        }

    override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> =
        readingBookmarkDao.observeReadingBookmark(NcodeNormalizer.normalize(ncode))
            .map { it?.toModel() }

    override suspend fun isBookmarked(ncode: String): Boolean =
        novelDao.getNovel(NcodeNormalizer.normalize(ncode)) != null

    override suspend fun hasDownloadedEpisodes(ncode: String): Boolean =
        episodeDao.getEpisodes(NcodeNormalizer.normalize(ncode)).isNotEmpty()

    override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) {
        val normalized = NcodeNormalizer.normalize(novelDetail.ncode)
        val existing = novelDao.getNovel(normalized)
        val now = System.currentTimeMillis()
        novelDao.upsertNovel(
            NovelEntity(
                ncode = normalized,
                title = novelDetail.title,
                author = novelDetail.author,
                genre = novelDetail.genre,
                novelType = novelDetail.novelType,
                lastUpdatedAt = novelDetail.lastUpdatedAt,
                isCompleted = novelDetail.isCompleted,
                synopsis = novelDetail.synopsis,
                globalPoint = novelDetail.globalPoint,
                episodeCount = novelDetail.episodeCount,
                bookmarkedAt = existing?.bookmarkedAt ?: now,
                lastViewedAt = lastViewedAt ?: existing?.lastViewedAt ?: now,
            ),
        )
    }

    override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) {
        novelDao.updateLastViewedAt(NcodeNormalizer.normalize(ncode), viewedAt)
    }

    override suspend fun unbookmarkNovel(ncode: String) {
        val normalized = NcodeNormalizer.normalize(ncode)
        readingBookmarkDao.deleteReadingBookmark(normalized)
        episodeDao.deleteAllEpisodes(normalized)
        novelDao.deleteNovel(normalized)
    }

    override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? =
        readingBookmarkDao.getReadingBookmark(NcodeNormalizer.normalize(ncode))?.toModel()

    override suspend fun saveReadingBookmark(
        ncode: String,
        episodeNumber: Int,
        paragraphIndex: Int,
        charOffset: Int,
    ) {
        val normalized = NcodeNormalizer.normalize(ncode)
        if (novelDao.getNovel(normalized) == null) return
        readingBookmarkDao.upsertReadingBookmark(
            ReadingBookmarkEntity(
                ncode = normalized,
                episodeNumber = episodeNumber.coerceAtLeast(1),
                paragraphIndex = paragraphIndex.coerceAtLeast(0),
                charOffset = charOffset.coerceAtLeast(0),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val preferencesDataSource: UserPreferencesDataSource,
) : SettingsRepository {
    override fun observeReadingMode(): Flow<ReadingMode> = preferencesDataSource.readingMode

    override suspend fun setReadingMode(mode: ReadingMode) {
        preferencesDataSource.setReadingMode(mode)
    }

    override fun observeOfflineMode(): Flow<Boolean> = preferencesDataSource.isOfflineMode

    override suspend fun setOfflineMode(enabled: Boolean) {
        preferencesDataSource.setOfflineMode(enabled)
    }
}

internal fun NovelEntity.toSummary(): NovelSummary = NovelSummary(
    ncode = ncode,
    title = title,
    author = author,
    genre = genre,
    novelType = novelType,
    lastUpdatedAt = lastUpdatedAt,
    isCompleted = isCompleted,
    synopsis = synopsis,
    globalPoint = globalPoint,
    episodeCount = episodeCount,
    lastViewedAt = lastViewedAt.takeIf { it > 0L },
)

internal fun ReadingBookmarkEntity.toModel(): ReadingBookmark = ReadingBookmark(
    ncode = ncode,
    episodeNumber = episodeNumber,
    paragraphIndex = paragraphIndex,
    charOffset = charOffset,
    updatedAt = updatedAt,
)
