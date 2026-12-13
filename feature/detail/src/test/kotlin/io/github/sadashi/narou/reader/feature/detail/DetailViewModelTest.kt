package io.github.sadashi.narou.reader.feature.detail

import androidx.lifecycle.SavedStateHandle
import io.github.sadashi.narou.reader.core.common.NetworkMonitor
import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.usecase.CheckWifiConnectionUseCase
import io.github.sadashi.narou.reader.usecase.DeleteDownloadedEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.DownloadEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.GetNovelDetailUseCase
import io.github.sadashi.narou.reader.usecase.ObserveNovelLocalStatusUseCase
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.RecordNovelViewedUseCase
import io.github.sadashi.narou.reader.usecase.ToggleBookmarkUseCase
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import io.github.sadashi.narou.reader.usecase.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `unbookmarking with downloaded episodes asks for confirmation and deletes on confirm`() = runTest {
        val isBookmarkedFlow = MutableStateFlow(true)
        val downloadedFlow = MutableStateFlow(setOf(1))
        val readingBookmarkFlow = MutableStateFlow<ReadingBookmark?>(
            ReadingBookmark(ncode = "n1234ab", episodeNumber = 2, paragraphIndex = 4, charOffset = 10),
        )
        val bookmarkRepo = object : BookmarkRepository {
            override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> = emptyFlow()
            override fun observeIsBookmarked(ncode: String): Flow<Boolean> = isBookmarkedFlow
            override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> = downloadedFlow
            override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> = readingBookmarkFlow
            override suspend fun isBookmarked(ncode: String): Boolean = isBookmarkedFlow.value
            override suspend fun hasDownloadedEpisodes(ncode: String): Boolean = downloadedFlow.value.isNotEmpty()
            override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) {
                isBookmarkedFlow.value = true
            }

            override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) = Unit

            override suspend fun unbookmarkNovel(ncode: String) {
                isBookmarkedFlow.value = false
                downloadedFlow.value = emptySet()
                readingBookmarkFlow.value = null
            }

            override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? = readingBookmarkFlow.value
            override suspend fun saveReadingBookmark(
                ncode: String,
                episodeNumber: Int,
                paragraphIndex: Int,
                charOffset: Int,
            ) {
                readingBookmarkFlow.value = ReadingBookmark(ncode, episodeNumber, paragraphIndex, charOffset)
            }
        }
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = NovelDetail(
                ncode = ncode,
                title = "テスト作品",
                author = "作者",
                genre = "ファンタジー",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/11/28 10:00",
                isCompleted = false,
                synopsis = "あらすじ",
                globalPoint = 100,
                episodeCount = 2,
                episodes = listOf(
                    EpisodeSummary(ncode, 1, "第1話", null, "2026/11/28 10:00", isDownloaded = true),
                    EpisodeSummary(ncode, 2, "第2話", null, "2026/11/28 10:00", isDownloaded = false),
                ),
                isBookmarked = true,
                downloadedEpisodeCount = 1,
            )

            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> =
                flowOf(DownloadProgress(episodeNumbers.size, episodeNumbers.size))

            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val networkMonitor = object : NetworkMonitor {
            override fun isWifiConnected(): Boolean = true
            override fun isOnline(): Boolean = true
        }

        val viewModel = DetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("ncode" to "n1234ab")),
            getNovelDetailUseCase = GetNovelDetailUseCase(novelRepo),
            toggleBookmarkUseCase = ToggleBookmarkUseCase(bookmarkRepo),
            downloadEpisodesUseCase = DownloadEpisodesUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            observeNovelLocalStatusUseCase = ObserveNovelLocalStatusUseCase(bookmarkRepo),
            checkWifiConnectionUseCase = CheckWifiConnectionUseCase(networkMonitor),
            recordNovelViewedUseCase = RecordNovelViewedUseCase(bookmarkRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(fakeSettingsRepository(offline = false)),
        )
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.readingBookmark?.episodeNumber)

        viewModel.onBookmarkClick()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showUnbookmarkConfirmDialog)

        viewModel.onConfirmUnbookmark()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showUnbookmarkConfirmDialog)
        assertFalse(viewModel.uiState.value.novelDetail!!.isBookmarked)
        assertNull(viewModel.uiState.value.readingBookmark)
    }

    @Test
    fun `opening DetailViewModel records lastViewedAt and passes openedAt when bookmarking`() = runTest {
        val isBookmarkedFlow = MutableStateFlow(false)
        var recordedViewedAt: Long? = null
        var bookmarkedWithViewedAt: Long? = null

        val bookmarkRepo = object : BookmarkRepository {
            override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> = emptyFlow()
            override fun observeIsBookmarked(ncode: String): Flow<Boolean> = isBookmarkedFlow
            override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> = emptyFlow()
            override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> = emptyFlow()
            override suspend fun isBookmarked(ncode: String): Boolean = isBookmarkedFlow.value
            override suspend fun hasDownloadedEpisodes(ncode: String): Boolean = false
            override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) {
                bookmarkedWithViewedAt = lastViewedAt
                isBookmarkedFlow.value = true
            }

            override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) {
                recordedViewedAt = viewedAt
            }

            override suspend fun unbookmarkNovel(ncode: String) = Unit
            override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? = null
            override suspend fun saveReadingBookmark(
                ncode: String,
                episodeNumber: Int,
                paragraphIndex: Int,
                charOffset: Int,
            ) = Unit
        }
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = NovelDetail(
                ncode = ncode,
                title = "テスト作品",
                author = "作者",
                genre = "ファンタジー",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/11/28 10:00",
                isCompleted = false,
                synopsis = "あらすじ",
                globalPoint = 100,
                episodeCount = 1,
                episodes = listOf(EpisodeSummary(ncode, 1, "第1話", null, "2026/11/28 10:00")),
                isBookmarked = false,
                downloadedEpisodeCount = 0,
            )

            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val networkMonitor = object : NetworkMonitor {
            override fun isWifiConnected(): Boolean = true
            override fun isOnline(): Boolean = true
        }

        val viewModel = DetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("ncode" to "n1234ab")),
            getNovelDetailUseCase = GetNovelDetailUseCase(novelRepo),
            toggleBookmarkUseCase = ToggleBookmarkUseCase(bookmarkRepo),
            downloadEpisodesUseCase = DownloadEpisodesUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            observeNovelLocalStatusUseCase = ObserveNovelLocalStatusUseCase(bookmarkRepo),
            checkWifiConnectionUseCase = CheckWifiConnectionUseCase(networkMonitor),
            recordNovelViewedUseCase = RecordNovelViewedUseCase(bookmarkRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(fakeSettingsRepository(offline = false)),
        )
        advanceUntilIdle()

        assertTrue((recordedViewedAt ?: 0L) > 0L)

        viewModel.onBookmarkClick()
        advanceUntilIdle()

        assertEquals(recordedViewedAt, bookmarkedWithViewedAt)
    }

    @Test
    fun `download button is blocked when offline mode is enabled`() = runTest {
        val bookmarkRepo = object : BookmarkRepository {
            override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> = emptyFlow()
            override fun observeIsBookmarked(ncode: String): Flow<Boolean> = MutableStateFlow(true)
            override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> = emptyFlow()
            override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> = emptyFlow()
            override suspend fun isBookmarked(ncode: String): Boolean = true
            override suspend fun hasDownloadedEpisodes(ncode: String): Boolean = false
            override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) = Unit
            override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) = Unit
            override suspend fun unbookmarkNovel(ncode: String) = Unit
            override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? = null
            override suspend fun saveReadingBookmark(ncode: String, episodeNumber: Int, paragraphIndex: Int, charOffset: Int) = Unit
        }
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = NovelDetail(
                ncode = ncode,
                title = "テスト作品",
                author = "作者",
                genre = "ファンタジー",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/11/28 10:00",
                isCompleted = false,
                synopsis = "あらすじ",
                globalPoint = 100,
                episodeCount = 1,
                episodes = listOf(EpisodeSummary(ncode, 1, "第1話", null, "2026/11/28 10:00", isDownloaded = true)),
                isBookmarked = true,
                downloadedEpisodeCount = 1,
            )
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val networkMonitor = object : NetworkMonitor {
            override fun isWifiConnected(): Boolean = true
            override fun isOnline(): Boolean = true
        }

        val viewModel = DetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("ncode" to "n1234ab")),
            getNovelDetailUseCase = GetNovelDetailUseCase(novelRepo),
            toggleBookmarkUseCase = ToggleBookmarkUseCase(bookmarkRepo),
            downloadEpisodesUseCase = DownloadEpisodesUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            observeNovelLocalStatusUseCase = ObserveNovelLocalStatusUseCase(bookmarkRepo),
            checkWifiConnectionUseCase = CheckWifiConnectionUseCase(networkMonitor),
            recordNovelViewedUseCase = RecordNovelViewedUseCase(bookmarkRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(fakeSettingsRepository(offline = true)),
        )
        advanceUntilIdle()

        viewModel.onDownloadButtonClick()
        assertFalse(viewModel.uiState.value.showDownloadRangeDialog)
        assertEquals("オフラインモードがONのためダウンロードできません", viewModel.uiState.value.statusMessage)
    }

    private fun fakeSettingsRepository(offline: Boolean): SettingsRepository = object : SettingsRepository {
        override fun observeReadingMode(): Flow<ReadingMode> = MutableStateFlow(ReadingMode.HORIZONTAL)
        override suspend fun setReadingMode(mode: ReadingMode) = Unit
        override fun observeOfflineMode(): Flow<Boolean> = MutableStateFlow(offline)
        override suspend fun setOfflineMode(enabled: Boolean) = Unit
    }
}
