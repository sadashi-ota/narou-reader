package io.github.sadashi.narou.reader.core.data

import io.github.sadashi.narou.reader.core.common.NcodeNormalizer
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeDao
import io.github.sadashi.narou.reader.core.database.NovelDao
import io.github.sadashi.narou.reader.core.database.NovelEntity
import io.github.sadashi.narou.reader.core.datastore.UserPreferencesDataSource
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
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

    override suspend fun isBookmarked(ncode: String): Boolean =
        novelDao.getNovel(NcodeNormalizer.normalize(ncode)) != null

    override suspend fun hasDownloadedEpisodes(ncode: String): Boolean =
        episodeDao.getEpisodes(NcodeNormalizer.normalize(ncode)).isNotEmpty()

    override suspend fun bookmarkNovel(novelDetail: NovelDetail) {
        val normalized = NcodeNormalizer.normalize(novelDetail.ncode)
        val existing = novelDao.getNovel(normalized)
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
                bookmarkedAt = existing?.bookmarkedAt ?: System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun unbookmarkNovel(ncode: String) {
        val normalized = NcodeNormalizer.normalize(ncode)
        episodeDao.deleteAllEpisodes(normalized)
        novelDao.deleteNovel(normalized)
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
)
