package io.github.sadashi.narou.reader.core.data

import io.github.sadashi.narou.reader.core.common.NcodeNormalizer
import io.github.sadashi.narou.reader.core.common.NetworkMonitor
import io.github.sadashi.narou.reader.core.common.OfflineModeProvider
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeDao
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeEntity
import io.github.sadashi.narou.reader.core.database.NovelDao
import io.github.sadashi.narou.reader.core.database.NovelEntity
import io.github.sadashi.narou.reader.core.model.AppError
import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import io.github.sadashi.narou.reader.core.model.EpisodeUpdateStatus
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.core.network.NarouNetworkDataSource
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NovelRepositoryImpl @Inject constructor(
    private val networkDataSource: NarouNetworkDataSource,
    private val novelDao: NovelDao,
    private val episodeDao: DownloadedEpisodeDao,
    private val networkMonitor: NetworkMonitor,
    private val offlineModeProvider: OfflineModeProvider,
) : NovelRepository {

    private data class CachedToc(
        val detail: NovelDetail,
        val fetchedAtMillis: Long,
    )

    private val tocCache = ConcurrentHashMap<String, CachedToc>()

    override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult {
        if (offlineModeProvider.isOfflineMode()) {
            throw AppError.Offline("オフラインモードがONのため検索できません")
        }
        return networkDataSource.searchNovels(query = query, start = start, limit = limit)
    }

    override suspend fun getNovelDetail(ncode: String): NovelDetail {
        val normalized = NcodeNormalizer.normalize(ncode)
        val localNovel = novelDao.getNovel(normalized)
        val downloadedEpisodes = episodeDao.getEpisodes(normalized)
        val downloadedByNumber = downloadedEpisodes.associateBy { it.episodeNumber }

        if (offlineModeProvider.isOfflineMode()) {
            return if (localNovel != null) {
                buildOfflineNovelDetail(localNovel, downloadedEpisodes)
            } else {
                throw AppError.Offline("オフラインモードがONのため作品情報を取得できません")
            }
        }

        return try {
            val remoteDetail = networkDataSource.fetchNovelDetail(normalized)
            tocCache[normalized] = CachedToc(remoteDetail, System.currentTimeMillis())

            val mergedEpisodes = remoteDetail.episodes.map { ep ->
                val localEp = downloadedByNumber[ep.episodeNumber]
                ep.copy(
                    isDownloaded = localEp != null,
                    hasUpdate = localEp != null &&
                        ep.lastUpdatedAt.isNotBlank() &&
                        localEp.lastUpdatedAt != ep.lastUpdatedAt,
                )
            }

            remoteDetail.copy(
                episodes = mergedEpisodes,
                isBookmarked = localNovel != null,
                downloadedEpisodeCount = downloadedEpisodes.size,
            )
        } catch (e: Exception) {
            if (localNovel != null) {
                buildOfflineNovelDetail(localNovel, downloadedEpisodes)
            } else {
                throw e
            }
        }
    }

    override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> =
        flow {
            if (offlineModeProvider.isOfflineMode()) {
                throw AppError.Offline("オフラインモードがONのためダウンロードできません")
            }
            val normalized = NcodeNormalizer.normalize(ncode)
            val targets = episodeNumbers.distinct().sorted()
            if (targets.isEmpty()) {
                emit(DownloadProgress(0, 0, null))
                return@flow
            }

            emit(DownloadProgress(0, targets.size, targets.first()))

            val remoteDetail = getOrFetchToc(normalized, forceRefresh = false)
            if (novelDao.getNovel(normalized) == null) {
                val now = System.currentTimeMillis()
                novelDao.upsertNovel(remoteDetail.toEntity(bookmarkedAt = now, lastViewedAt = now))
            }

            val tocByNumber = remoteDetail.episodes.associateBy { it.episodeNumber }
            targets.forEachIndexed { index, epNumber ->
                if (offlineModeProvider.isOfflineMode()) {
                    throw AppError.Offline("オフラインモードがONのためダウンロードできません")
                }
                val tocEp = tocByNumber[epNumber]
                val content = networkDataSource.fetchEpisodeContent(
                    ncode = normalized,
                    episodeNumber = epNumber,
                    novelType = remoteDetail.novelType,
                )
                val effectiveUpdatedAt = tocEp?.lastUpdatedAt?.takeIf { it.isNotBlank() }
                    ?: content.lastUpdatedAt.ifBlank { remoteDetail.lastUpdatedAt }

                episodeDao.upsertEpisode(
                    DownloadedEpisodeEntity(
                        ncode = normalized,
                        episodeNumber = epNumber,
                        title = tocEp?.title?.takeIf { it.isNotBlank() } ?: content.episodeTitle,
                        chapterTitle = tocEp?.chapterTitle,
                        bodyLines = content.bodyParagraphs.joinToString("\n"),
                        prefaceLines = content.prefaceParagraphs.joinToString("\n"),
                        afterwordLines = content.afterwordParagraphs.joinToString("\n"),
                        lastUpdatedAt = effectiveUpdatedAt,
                        downloadedAt = System.currentTimeMillis(),
                    ),
                )
                emit(
                    DownloadProgress(
                        completedCount = index + 1,
                        totalCount = targets.size,
                        currentEpisodeNumber = epNumber,
                    ),
                )
            }
        }

    override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) {
        val normalized = NcodeNormalizer.normalize(ncode)
        if (episodeNumbers == null) {
            episodeDao.deleteAllEpisodes(normalized)
        } else {
            episodeNumbers.forEach { epNum ->
                episodeDao.deleteEpisode(normalized, epNum)
            }
        }
    }

    override suspend fun getEpisode(
        ncode: String,
        episodeNumber: Int,
        totalEpisodesHint: Int?,
        novelTypeHint: NovelType?,
    ): EpisodeDetail {
        val normalized = NcodeNormalizer.normalize(ncode)
        val localNovel = novelDao.getNovel(normalized)
        val localEpisode = episodeDao.getEpisode(normalized, episodeNumber)
        val isOfflineMode = offlineModeProvider.isOfflineMode()

        val tocDetail = when {
            isOfflineMode -> null
            networkMonitor.isOnline() ->
                runCatching { getOrFetchToc(normalized, forceRefresh = false) }.getOrNull()
            else -> tocCache[normalized]?.detail
        }

        val totalEpisodes = tocDetail?.episodeCount
            ?: totalEpisodesHint
            ?: localNovel?.episodeCount
            ?: episodeNumber

        val novelType = tocDetail?.novelType
            ?: novelTypeHint
            ?: localNovel?.novelType
            ?: NovelType.SERIALIZED

        if (localEpisode != null) {
            val remoteEp = tocDetail?.episodes?.firstOrNull { it.episodeNumber == episodeNumber }
            val updateStatus = when {
                remoteEp == null -> EpisodeUpdateStatus.OFFLINE_UNCHECKED
                remoteEp.lastUpdatedAt.isBlank() || localEpisode.lastUpdatedAt.isBlank() ->
                    EpisodeUpdateStatus.LATEST
                remoteEp.lastUpdatedAt == localEpisode.lastUpdatedAt -> EpisodeUpdateStatus.LATEST
                else -> EpisodeUpdateStatus.HAS_UPDATE
            }

            return EpisodeDetail(
                ncode = normalized,
                novelTitle = tocDetail?.title ?: localNovel?.title ?: normalized,
                author = tocDetail?.author ?: localNovel?.author.orEmpty(),
                episodeNumber = episodeNumber,
                totalEpisodes = totalEpisodes.coerceAtLeast(episodeNumber),
                episodeTitle = localEpisode.title,
                bodyParagraphs = splitLines(localEpisode.bodyLines),
                prefaceParagraphs = splitLines(localEpisode.prefaceLines),
                afterwordParagraphs = splitLines(localEpisode.afterwordLines),
                lastUpdatedAt = localEpisode.lastUpdatedAt,
                isFromDatabase = true,
                updateStatus = updateStatus,
                hasPrevious = episodeNumber > 1,
                hasNext = episodeNumber < totalEpisodes,
            )
        }

        if (isOfflineMode) {
            throw AppError.Offline("オフラインモードがONのため、未ダウンロードのエピソードは表示できません")
        }

        val content = networkDataSource.fetchEpisodeContent(
            ncode = normalized,
            episodeNumber = episodeNumber,
            novelType = novelType,
        )
        val remoteEp = tocDetail?.episodes?.firstOrNull { it.episodeNumber == episodeNumber }
        return EpisodeDetail(
            ncode = normalized,
            novelTitle = tocDetail?.title ?: localNovel?.title ?: content.novelTitle,
            author = tocDetail?.author ?: localNovel?.author ?: content.author,
            episodeNumber = episodeNumber,
            totalEpisodes = totalEpisodes.coerceAtLeast(episodeNumber),
            episodeTitle = remoteEp?.title?.takeIf { it.isNotBlank() } ?: content.episodeTitle,
            bodyParagraphs = content.bodyParagraphs,
            prefaceParagraphs = content.prefaceParagraphs,
            afterwordParagraphs = content.afterwordParagraphs,
            lastUpdatedAt = remoteEp?.lastUpdatedAt?.takeIf { it.isNotBlank() }
                ?: content.lastUpdatedAt,
            isFromDatabase = false,
            updateStatus = EpisodeUpdateStatus.ONLINE_ONLY,
            hasPrevious = episodeNumber > 1,
            hasNext = episodeNumber < totalEpisodes,
        )
    }

    override suspend fun updateEpisodeFromWeb(
        ncode: String,
        episodeNumber: Int,
        totalEpisodesHint: Int?,
        novelTypeHint: NovelType?,
    ): EpisodeDetail {
        if (offlineModeProvider.isOfflineMode()) {
            throw AppError.Offline("オフラインモードがONのため更新できません")
        }
        val normalized = NcodeNormalizer.normalize(ncode)
        val tocDetail = getOrFetchToc(normalized, forceRefresh = true)
        val remoteEp = tocDetail.episodes.firstOrNull { it.episodeNumber == episodeNumber }
        val novelType = tocDetail.novelType

        val content = networkDataSource.fetchEpisodeContent(
            ncode = normalized,
            episodeNumber = episodeNumber,
            novelType = novelType,
        )

        val effectiveUpdatedAt = remoteEp?.lastUpdatedAt?.takeIf { it.isNotBlank() }
            ?: content.lastUpdatedAt.ifBlank { tocDetail.lastUpdatedAt }
        val effectiveTitle = remoteEp?.title?.takeIf { it.isNotBlank() } ?: content.episodeTitle

        if (novelDao.getNovel(normalized) == null) {
            val now = System.currentTimeMillis()
            novelDao.upsertNovel(tocDetail.toEntity(bookmarkedAt = now, lastViewedAt = now))
        }

        episodeDao.upsertEpisode(
            DownloadedEpisodeEntity(
                ncode = normalized,
                episodeNumber = episodeNumber,
                title = effectiveTitle,
                chapterTitle = remoteEp?.chapterTitle,
                bodyLines = content.bodyParagraphs.joinToString("\n"),
                prefaceLines = content.prefaceParagraphs.joinToString("\n"),
                afterwordLines = content.afterwordParagraphs.joinToString("\n"),
                lastUpdatedAt = effectiveUpdatedAt,
                downloadedAt = System.currentTimeMillis(),
            ),
        )

        val totalEpisodes = tocDetail.episodeCount.coerceAtLeast(totalEpisodesHint ?: episodeNumber)
        return EpisodeDetail(
            ncode = normalized,
            novelTitle = tocDetail.title,
            author = tocDetail.author,
            episodeNumber = episodeNumber,
            totalEpisodes = totalEpisodes,
            episodeTitle = effectiveTitle,
            bodyParagraphs = content.bodyParagraphs,
            prefaceParagraphs = content.prefaceParagraphs,
            afterwordParagraphs = content.afterwordParagraphs,
            lastUpdatedAt = effectiveUpdatedAt,
            isFromDatabase = true,
            updateStatus = EpisodeUpdateStatus.LATEST,
            hasPrevious = episodeNumber > 1,
            hasNext = episodeNumber < totalEpisodes,
        )
    }

    override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = flow {
        if (offlineModeProvider.isOfflineMode()) {
            throw AppError.Offline("オフラインモードがONのため更新できません")
        }
        val bookmarkedNovels = novelDao.getAllNovels()
        val novelsWithDownloads = bookmarkedNovels.filter { novel ->
            episodeDao.getEpisodes(novel.ncode).isNotEmpty()
        }

        if (novelsWithDownloads.isEmpty()) {
            emit(RefreshProgress(completedNovels = 0, totalNovels = 0))
            return@flow
        }

        var updatedEpisodesCount = 0
        novelsWithDownloads.forEachIndexed { index, localNovel ->
            emit(
                RefreshProgress(
                    completedNovels = index,
                    totalNovels = novelsWithDownloads.size,
                    currentNovelTitle = localNovel.title,
                    updatedEpisodesCount = updatedEpisodesCount,
                ),
            )

            if (offlineModeProvider.isOfflineMode()) {
                throw AppError.Offline("オフラインモードがONのため更新できません")
            }
            val remoteDetail = getOrFetchToc(localNovel.ncode, forceRefresh = true)
            if (localNovel.lastUpdatedAt != remoteDetail.lastUpdatedAt) {
                val localEpisodes = episodeDao.getEpisodes(localNovel.ncode)
                val remoteByNumber = remoteDetail.episodes.associateBy { it.episodeNumber }

                for (localEp in localEpisodes) {
                    val remoteEp = remoteByNumber[localEp.episodeNumber] ?: continue
                    if (localEp.lastUpdatedAt != remoteEp.lastUpdatedAt) {
                        if (offlineModeProvider.isOfflineMode()) {
                            throw AppError.Offline("オフラインモードがONのため更新できません")
                        }
                        val content = networkDataSource.fetchEpisodeContent(
                            ncode = localNovel.ncode,
                            episodeNumber = localEp.episodeNumber,
                            novelType = remoteDetail.novelType,
                        )
                        episodeDao.upsertEpisode(
                            DownloadedEpisodeEntity(
                                ncode = localNovel.ncode,
                                episodeNumber = localEp.episodeNumber,
                                title = remoteEp.title.ifBlank { content.episodeTitle },
                                chapterTitle = remoteEp.chapterTitle,
                                bodyLines = content.bodyParagraphs.joinToString("\n"),
                                prefaceLines = content.prefaceParagraphs.joinToString("\n"),
                                afterwordLines = content.afterwordParagraphs.joinToString("\n"),
                                lastUpdatedAt = remoteEp.lastUpdatedAt.ifBlank {
                                    content.lastUpdatedAt
                                },
                                downloadedAt = System.currentTimeMillis(),
                            ),
                        )
                        updatedEpisodesCount++
                    }
                }

                // Update stored novel metadata after episode updates
                novelDao.upsertNovel(
                    remoteDetail.toEntity(
                        bookmarkedAt = localNovel.bookmarkedAt,
                        lastViewedAt = localNovel.lastViewedAt,
                    ),
                )
            }

            emit(
                RefreshProgress(
                    completedNovels = index + 1,
                    totalNovels = novelsWithDownloads.size,
                    currentNovelTitle = localNovel.title,
                    updatedEpisodesCount = updatedEpisodesCount,
                ),
            )
        }
    }

    private suspend fun getOrFetchToc(ncode: String, forceRefresh: Boolean): NovelDetail {
        val now = System.currentTimeMillis()
        val cached = tocCache[ncode]
        if (!forceRefresh && cached != null && now - cached.fetchedAtMillis < TOC_CACHE_TTL_MS) {
            return cached.detail
        }
        val fetched = networkDataSource.fetchNovelDetail(ncode)
        tocCache[ncode] = CachedToc(fetched, now)
        return fetched
    }

    private fun buildOfflineNovelDetail(
        novel: NovelEntity,
        downloadedEpisodes: List<DownloadedEpisodeEntity>,
    ): NovelDetail = NovelDetail(
        ncode = novel.ncode,
        title = novel.title,
        author = novel.author,
        genre = novel.genre,
        novelType = novel.novelType,
        lastUpdatedAt = novel.lastUpdatedAt,
        isCompleted = novel.isCompleted,
        synopsis = novel.synopsis,
        globalPoint = novel.globalPoint,
        episodeCount = novel.episodeCount,
        episodes = downloadedEpisodes.map { ep ->
            EpisodeSummary(
                ncode = ep.ncode,
                episodeNumber = ep.episodeNumber,
                title = ep.title,
                chapterTitle = ep.chapterTitle,
                lastUpdatedAt = ep.lastUpdatedAt,
                isDownloaded = true,
                hasUpdate = false,
            )
        },
        isBookmarked = true,
        downloadedEpisodeCount = downloadedEpisodes.size,
    )

    private fun NovelDetail.toEntity(bookmarkedAt: Long, lastViewedAt: Long): NovelEntity = NovelEntity(
        ncode = NcodeNormalizer.normalize(ncode),
        title = title,
        author = author,
        genre = genre,
        novelType = novelType,
        lastUpdatedAt = lastUpdatedAt,
        isCompleted = isCompleted,
        synopsis = synopsis,
        globalPoint = globalPoint,
        episodeCount = episodeCount,
        bookmarkedAt = bookmarkedAt,
        lastViewedAt = lastViewedAt,
    )

    private fun splitLines(raw: String): List<String> =
        if (raw.isEmpty()) emptyList() else raw.split("\n")

    private companion object {
        const val TOC_CACHE_TTL_MS = 60_000L
    }
}
