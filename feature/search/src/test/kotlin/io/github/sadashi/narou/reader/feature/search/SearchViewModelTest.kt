package io.github.sadashi.narou.reader.feature.search

import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.SearchNovelsUseCase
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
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
    fun `search updates novels and totalCount and loadMore appends`() = runTest {
        val repo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult {
                return if (start == 1) {
                    SearchResult(
                        totalCount = 2,
                        novels = listOf(
                            NovelSummary("n0001a", "作品1", "作者1", "恋愛", NovelType.SERIALIZED, "2026/11/28 10:00"),
                        ),
                    )
                } else {
                    SearchResult(
                        totalCount = 2,
                        novels = listOf(
                            NovelSummary("n0002a", "作品2", "作者2", "ファンタジー", NovelType.SHORT_STORY, "2026/11/28 11:00"),
                        ),
                    )
                }
            }

            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }

        val settingsRepo = fakeSettingsRepository(offline = false)
        val viewModel = SearchViewModel(
            searchNovelsUseCase = SearchNovelsUseCase(repo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
        )
        advanceUntilIdle()
        viewModel.onQueryChange("転生")
        viewModel.search()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.novels.size)
        assertTrue(viewModel.uiState.value.canLoadMore)

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.novels.size)
        assertFalse(viewModel.uiState.value.canLoadMore)
    }

    @Test
    fun `search does not call repository when offline mode is enabled`() = runTest {
        var searchCalled = false
        val repo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult {
                searchCalled = true
                return SearchResult(0, emptyList())
            }

            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> = emptyFlow()
        }

        val viewModel = SearchViewModel(
            searchNovelsUseCase = SearchNovelsUseCase(repo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(fakeSettingsRepository(offline = true)),
        )
        advanceUntilIdle()

        viewModel.onQueryChange("転生")
        viewModel.search()
        advanceUntilIdle()

        assertFalse(searchCalled)
        assertTrue(viewModel.uiState.value.isOfflineMode)
        assertEquals("オフラインモードがONのため検索できません", viewModel.uiState.value.errorMessage)
    }

    private fun fakeSettingsRepository(offline: Boolean): SettingsRepository = object : SettingsRepository {
        override fun observeReadingMode(): Flow<ReadingMode> = MutableStateFlow(ReadingMode.HORIZONTAL)
        override suspend fun setReadingMode(mode: ReadingMode) = Unit
        override fun observeOfflineMode(): Flow<Boolean> = MutableStateFlow(offline)
        override suspend fun setOfflineMode(enabled: Boolean) = Unit
    }
}
