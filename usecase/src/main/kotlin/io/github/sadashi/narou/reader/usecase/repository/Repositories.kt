package io.github.sadashi.narou.reader.usecase.repository

import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.core.model.SearchResult
import kotlinx.coroutines.flow.Flow

interface NovelRepository {
    suspend fun searchNovels(query: String, start: Int = 1, limit: Int = 20): SearchResult

    suspend fun getNovelDetail(ncode: String): NovelDetail

    fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress>

    suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>? = null)

    suspend fun getEpisode(
        ncode: String,
        episodeNumber: Int,
        totalEpisodesHint: Int? = null,
        novelTypeHint: NovelType? = null,
    ): EpisodeDetail

    suspend fun updateEpisodeFromWeb(
        ncode: String,
        episodeNumber: Int,
        totalEpisodesHint: Int? = null,
        novelTypeHint: NovelType? = null,
    ): EpisodeDetail

    fun refreshAllDownloadedNovels(): Flow<RefreshProgress>
}

interface BookmarkRepository {
    fun observeBookmarkedNovels(): Flow<List<NovelSummary>>
    fun observeIsBookmarked(ncode: String): Flow<Boolean>
    fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>>
    fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?>
    suspend fun isBookmarked(ncode: String): Boolean
    suspend fun hasDownloadedEpisodes(ncode: String): Boolean
    suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long? = null)
    suspend fun updateLastViewedAt(ncode: String, viewedAt: Long)
    suspend fun unbookmarkNovel(ncode: String)
    suspend fun getReadingBookmark(ncode: String): ReadingBookmark?
    suspend fun saveReadingBookmark(
        ncode: String,
        episodeNumber: Int,
        paragraphIndex: Int,
        charOffset: Int,
    )
}

interface SettingsRepository {
    fun observeReadingMode(): Flow<ReadingMode>
    suspend fun setReadingMode(mode: ReadingMode)
    fun observeOfflineMode(): Flow<Boolean>
    suspend fun setOfflineMode(enabled: Boolean)
}
