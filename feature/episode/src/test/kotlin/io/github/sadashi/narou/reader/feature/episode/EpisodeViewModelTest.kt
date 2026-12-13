package io.github.sadashi.narou.reader.feature.episode

import androidx.lifecycle.SavedStateHandle
import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.EpisodeUpdateStatus
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.usecase.DeleteDownloadedEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.GetEpisodeUseCase
import io.github.sadashi.narou.reader.usecase.GetReadingBookmarkUseCase
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.ObserveReadingModeUseCase
import io.github.sadashi.narou.reader.usecase.SaveReadingBookmarkUseCase
import io.github.sadashi.narou.reader.usecase.UpdateEpisodeFromWebUseCase
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import io.github.sadashi.narou.reader.usecase.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EpisodeViewModelTest {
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
    fun `updateFromWeb updates episode status to LATEST and supports next episode navigation`() = runTest {
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = EpisodeDetail(
                ncode = ncode,
                novelTitle = "作品",
                author = "作者",
                episodeNumber = episodeNumber,
                totalEpisodes = 2,
                episodeTitle = "第${episodeNumber}話",
                bodyParagraphs = listOf("本文$episodeNumber"),
                lastUpdatedAt = "2026/11/28 10:00",
                isFromDatabase = true,
                updateStatus = EpisodeUpdateStatus.HAS_UPDATE,
                hasPrevious = episodeNumber > 1,
                hasNext = episodeNumber < 2,
            )

            override suspend fun updateEpisodeFromWeb(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = getEpisode(ncode, episodeNumber, totalEpisodesHint, novelTypeHint).copy(
                bodyParagraphs = listOf("最新本文$episodeNumber"),
                updateStatus = EpisodeUpdateStatus.LATEST,
            )

            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val settingsRepo = createFakeSettingsRepository(ReadingMode.VERTICAL)

        val bookmarkRepo = FakeEpisodeBookmarkRepository()
        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "ncode" to "n1234ab",
                    "episodeNumber" to 1,
                    "totalEpisodes" to 2,
                    "novelType" to NovelType.SERIALIZED.name,
                ),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(novelRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        assertEquals(EpisodeUpdateStatus.HAS_UPDATE, viewModel.uiState.value.episode?.updateStatus)
        assertEquals(ReadingMode.VERTICAL, viewModel.uiState.value.readingMode)

        viewModel.updateFromWeb()
        advanceUntilIdle()
        assertEquals(EpisodeUpdateStatus.LATEST, viewModel.uiState.value.episode?.updateStatus)

        viewModel.onNextEpisode()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.episodeNumber)
    }

    @Test
    fun `loadEpisode when offline and not downloaded shows error and clears episode`() = runTest {
        val failingNetworkError = RuntimeException("ネットワークに接続できません")
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = if (episodeNumber == 1) {
                EpisodeDetail(
                    ncode = ncode,
                    novelTitle = "作品",
                    author = "作者",
                    episodeNumber = 1,
                    totalEpisodes = 2,
                    episodeTitle = "第1話",
                    bodyParagraphs = listOf("本文1"),
                    lastUpdatedAt = "2026/11/28 10:00",
                    isFromDatabase = true,
                    updateStatus = EpisodeUpdateStatus.OFFLINE_UNCHECKED,
                    hasPrevious = false,
                    hasNext = true,
                )
            } else {
                // 第2話はダウンロード済みでないためオフライン時にネットワークエラー
                throw failingNetworkError
            }

            override suspend fun updateEpisodeFromWeb(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = error("unused")

            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val settingsRepo = createFakeSettingsRepository(ReadingMode.HORIZONTAL)

        val bookmarkRepo = FakeEpisodeBookmarkRepository()
        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "ncode" to "n1234ab",
                    "episodeNumber" to 1,
                    "totalEpisodes" to 2,
                    "novelType" to NovelType.SERIALIZED.name,
                ),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(novelRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        // 第1話が正常に表示されている
        assertEquals(1, viewModel.uiState.value.episodeNumber)
        assertEquals("本文1", viewModel.uiState.value.episode?.bodyParagraphs?.firstOrNull())

        // 次へを押すと第2話の取得に失敗する（オフライン）
        viewModel.onNextEpisode()
        advanceUntilIdle()

        // エピソードがクリアされ、エラーメッセージが設定されていること
        assertEquals(null, viewModel.uiState.value.episode)
        assertEquals(failingNetworkError.message, viewModel.uiState.value.errorMessage)
        assertEquals(false, viewModel.uiState.value.isLoading)
    }

    @Test
    fun `restoreBookmark restores initial position and saveReadingBookmark persists updated position`() = runTest {
        val novelRepo = createSimpleNovelRepo()
        val settingsRepo = createFakeSettingsRepository(ReadingMode.VERTICAL)
        val bookmarkRepo = FakeEpisodeBookmarkRepository(
            savedBookmark = ReadingBookmark(
                ncode = "n1234ab",
                episodeNumber = 2,
                paragraphIndex = 7,
                charOffset = 15,
            ),
        )

        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "ncode" to "n1234ab",
                    "episodeNumber" to 2,
                    "totalEpisodes" to 3,
                    "novelType" to NovelType.SERIALIZED.name,
                    "restoreBookmark" to true,
                ),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(novelRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        assertEquals(7, viewModel.uiState.value.initialParagraphIndex)
        assertEquals(15, viewModel.uiState.value.initialCharOffset)

        viewModel.updateReadingPosition(paragraphIndex = 12, charOffset = 30)
        viewModel.saveReadingBookmark()
        advanceUntilIdle()

        assertEquals(2, bookmarkRepo.savedBookmark?.episodeNumber)
        assertEquals(12, bookmarkRepo.savedBookmark?.paragraphIndex)
        assertEquals(30, bookmarkRepo.savedBookmark?.charOffset)

        // Switching to next episode resets initial position to 0, 0
        viewModel.onNextEpisode()
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.episodeNumber)
        assertEquals(0, viewModel.uiState.value.initialParagraphIndex)
        assertEquals(0, viewModel.uiState.value.initialCharOffset)

        viewModel.updateReadingPosition(paragraphIndex = 4, charOffset = 8)
        viewModel.saveReadingBookmark()
        advanceUntilIdle()
        assertEquals(3, bookmarkRepo.savedBookmark?.episodeNumber)
        assertEquals(4, bookmarkRepo.savedBookmark?.paragraphIndex)
        assertEquals(8, bookmarkRepo.savedBookmark?.charOffset)
    }

    @Test
    fun `when restoreBookmark is false initial position stays at 0 even if bookmark exists`() = runTest {
        val novelRepo = createSimpleNovelRepo()
        val settingsRepo = createFakeSettingsRepository(ReadingMode.HORIZONTAL)
        val bookmarkRepo = FakeEpisodeBookmarkRepository(
            savedBookmark = ReadingBookmark(
                ncode = "n1234ab",
                episodeNumber = 2,
                paragraphIndex = 7,
                charOffset = 15,
            ),
        )

        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "ncode" to "n1234ab",
                    "episodeNumber" to 2,
                    "totalEpisodes" to 3,
                    "novelType" to NovelType.SERIALIZED.name,
                    "restoreBookmark" to false,
                ),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(novelRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.initialParagraphIndex)
        assertEquals(0, viewModel.uiState.value.initialCharOffset)
    }

    @Test
    fun `saveReadingBookmark does nothing when episode failed to load`() = runTest {
        val failingRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = throw RuntimeException("network error")

            override suspend fun updateEpisodeFromWeb(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = error("unused")

            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val settingsRepo = createFakeSettingsRepository(ReadingMode.HORIZONTAL)
        val bookmarkRepo = FakeEpisodeBookmarkRepository()

        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf("ncode" to "n1234ab", "episodeNumber" to 1, "totalEpisodes" to 2),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(failingRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(failingRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(failingRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        viewModel.saveReadingBookmark()
        advanceUntilIdle()
        assertNull(bookmarkRepo.savedBookmark)
    }

    @Test
    fun `onDeleteAndNextEpisode deletes current episode and loads next episode when saved in DB`() = runTest {
        val deletedCalls = mutableListOf<Pair<String, List<Int>?>>()
        val novelRepo = createSimpleNovelRepo(
            isFromDatabase = true,
            onDelete = { ncode, episodes -> deletedCalls += ncode to episodes },
        )
        val settingsRepo = createFakeSettingsRepository(ReadingMode.HORIZONTAL)
        val bookmarkRepo = FakeEpisodeBookmarkRepository()

        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "ncode" to "n1234ab",
                    "episodeNumber" to 1,
                    "totalEpisodes" to 3,
                    "novelType" to NovelType.SERIALIZED.name,
                ),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(novelRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        viewModel.onDeleteAndNextEpisode()
        advanceUntilIdle()

        assertEquals(listOf("n1234ab" to listOf(1)), deletedCalls)
        assertEquals(2, viewModel.uiState.value.episodeNumber)
        assertEquals(2, viewModel.uiState.value.episode?.episodeNumber)
        assertEquals("ダウンロード済みエピソードを削除しました", viewModel.uiState.value.statusMessage)
    }

    @Test
    fun `onDeleteAndNextEpisode does nothing when episode is not from DB or has no next episode`() = runTest {
        val deletedCalls = mutableListOf<Pair<String, List<Int>?>>()
        val onlineOnlyRepo = createSimpleNovelRepo(
            isFromDatabase = false,
            onDelete = { ncode, episodes -> deletedCalls += ncode to episodes },
        )
        val settingsRepo = createFakeSettingsRepository(ReadingMode.HORIZONTAL)

        val onlineViewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf("ncode" to "n1234ab", "episodeNumber" to 1, "totalEpisodes" to 3),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(onlineOnlyRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(onlineOnlyRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(onlineOnlyRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(FakeEpisodeBookmarkRepository()),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(FakeEpisodeBookmarkRepository()),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        onlineViewModel.onDeleteAndNextEpisode()
        advanceUntilIdle()
        assertEquals(emptyList<Pair<String, List<Int>?>>(), deletedCalls)
        assertEquals(1, onlineViewModel.uiState.value.episodeNumber)

        val lastEpisodeRepo = createSimpleNovelRepo(
            isFromDatabase = true,
            onDelete = { ncode, episodes -> deletedCalls += ncode to episodes },
        )
        val lastEpisodeViewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf("ncode" to "n1234ab", "episodeNumber" to 3, "totalEpisodes" to 3),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(lastEpisodeRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(lastEpisodeRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(lastEpisodeRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(FakeEpisodeBookmarkRepository()),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(FakeEpisodeBookmarkRepository()),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        lastEpisodeViewModel.onDeleteAndNextEpisode()
        advanceUntilIdle()
        assertEquals(emptyList<Pair<String, List<Int>?>>(), deletedCalls)
        assertEquals(3, lastEpisodeViewModel.uiState.value.episodeNumber)
    }

    private fun createFakeSettingsRepository(
        readingMode: ReadingMode,
        offlineMode: Boolean = false,
    ): SettingsRepository = object : SettingsRepository {
        override fun observeReadingMode(): Flow<ReadingMode> = MutableStateFlow(readingMode)
        override suspend fun setReadingMode(mode: ReadingMode) = Unit
        override fun observeOfflineMode(): Flow<Boolean> = MutableStateFlow(offlineMode)
        override suspend fun setOfflineMode(enabled: Boolean) = Unit
    }

    @Test
    fun `updateFromWeb does nothing when offline mode is enabled`() = runTest {
        var updateCalled = false
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail = EpisodeDetail(
                ncode = ncode,
                novelTitle = "作品",
                author = "作者",
                episodeNumber = episodeNumber,
                totalEpisodes = 2,
                episodeTitle = "第${episodeNumber}話",
                bodyParagraphs = listOf("本文"),
                lastUpdatedAt = "2026/11/28 10:00",
                isFromDatabase = true,
                updateStatus = EpisodeUpdateStatus.HAS_UPDATE,
                hasPrevious = false,
                hasNext = true,
            )

            override suspend fun updateEpisodeFromWeb(
                ncode: String,
                episodeNumber: Int,
                totalEpisodesHint: Int?,
                novelTypeHint: NovelType?,
            ): EpisodeDetail {
                updateCalled = true
                error("should not be called")
            }

            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }
        val settingsRepo = createFakeSettingsRepository(ReadingMode.HORIZONTAL, offlineMode = true)
        val bookmarkRepo = FakeEpisodeBookmarkRepository()
        val viewModel = EpisodeViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf("ncode" to "n1234ab", "episodeNumber" to 1, "totalEpisodes" to 2),
            ),
            getEpisodeUseCase = GetEpisodeUseCase(novelRepo),
            updateEpisodeFromWebUseCase = UpdateEpisodeFromWebUseCase(novelRepo),
            deleteDownloadedEpisodesUseCase = DeleteDownloadedEpisodesUseCase(novelRepo),
            getReadingBookmarkUseCase = GetReadingBookmarkUseCase(bookmarkRepo),
            saveReadingBookmarkUseCase = SaveReadingBookmarkUseCase(bookmarkRepo),
            saveScope = this,
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()

        viewModel.updateFromWeb()
        advanceUntilIdle()

        assertEquals(false, updateCalled)
        assertEquals("オフラインモードがONのため更新できません", viewModel.uiState.value.statusMessage)
    }

    private fun createSimpleNovelRepo(
        isFromDatabase: Boolean = true,
        onDelete: (String, List<Int>?) -> Unit = { _, _ -> },
    ): NovelRepository = object : NovelRepository {
        override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
        override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
        override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
        override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) {
            onDelete(ncode, episodeNumbers)
        }
        override suspend fun getEpisode(
            ncode: String,
            episodeNumber: Int,
            totalEpisodesHint: Int?,
            novelTypeHint: NovelType?,
        ): EpisodeDetail = EpisodeDetail(
            ncode = ncode,
            novelTitle = "作品",
            author = "作者",
            episodeNumber = episodeNumber,
            totalEpisodes = 3,
            episodeTitle = "第${episodeNumber}話",
            bodyParagraphs = listOf("本文$episodeNumber"),
            lastUpdatedAt = "2026/11/28 10:00",
            isFromDatabase = isFromDatabase,
            updateStatus = EpisodeUpdateStatus.LATEST,
            hasPrevious = episodeNumber > 1,
            hasNext = episodeNumber < 3,
        )

        override suspend fun updateEpisodeFromWeb(
            ncode: String,
            episodeNumber: Int,
            totalEpisodesHint: Int?,
            novelTypeHint: NovelType?,
        ): EpisodeDetail = error("unused")

        override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
    }
}

private class FakeEpisodeBookmarkRepository(
    var savedBookmark: ReadingBookmark? = null,
) : BookmarkRepository {
    override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> = emptyFlow()
    override fun observeIsBookmarked(ncode: String): Flow<Boolean> = MutableStateFlow(true)
    override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> = emptyFlow()
    override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> = MutableStateFlow(savedBookmark)
    override suspend fun isBookmarked(ncode: String): Boolean = true
    override suspend fun hasDownloadedEpisodes(ncode: String): Boolean = false
    override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) = Unit
    override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) = Unit
    override suspend fun unbookmarkNovel(ncode: String) {
        savedBookmark = null
    }

    override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? = savedBookmark

    override suspend fun saveReadingBookmark(
        ncode: String,
        episodeNumber: Int,
        paragraphIndex: Int,
        charOffset: Int,
    ) {
        savedBookmark = ReadingBookmark(
            ncode = ncode,
            episodeNumber = episodeNumber,
            paragraphIndex = paragraphIndex,
            charOffset = charOffset,
        )
    }
}
