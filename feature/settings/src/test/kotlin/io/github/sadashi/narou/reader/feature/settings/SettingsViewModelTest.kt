package io.github.sadashi.narou.reader.feature.settings

import io.github.sadashi.narou.reader.core.common.NetworkMonitor
import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.usecase.CheckWifiConnectionUseCase
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.ObserveReadingModeUseCase
import io.github.sadashi.narou.reader.usecase.RefreshDownloadedNovelsUseCase
import io.github.sadashi.narou.reader.usecase.SetOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.SetReadingModeUseCase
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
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
    fun `refresh shows wifi confirm dialog when wifi is disconnected`() = runTest {
        val modeFlow = MutableStateFlow(ReadingMode.HORIZONTAL)
        val offlineFlow = MutableStateFlow(false)
        val settingsRepo = object : SettingsRepository {
            override fun observeReadingMode(): Flow<ReadingMode> = modeFlow
            override suspend fun setReadingMode(mode: ReadingMode) {
                modeFlow.value = mode
            }

            override fun observeOfflineMode(): Flow<Boolean> = offlineFlow
            override suspend fun setOfflineMode(enabled: Boolean) {
                offlineFlow.value = enabled
            }
        }
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> =
                flowOf(RefreshProgress(1, 1, "作品A", 2))
        }
        val networkMonitor = object : NetworkMonitor {
            override fun isWifiConnected(): Boolean = false
            override fun isOnline(): Boolean = true
        }

        val viewModel = SettingsViewModel(
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            setReadingModeUseCase = SetReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
            setOfflineModeUseCase = SetOfflineModeUseCase(settingsRepo),
            refreshDownloadedNovelsUseCase = RefreshDownloadedNovelsUseCase(novelRepo),
            checkWifiConnectionUseCase = CheckWifiConnectionUseCase(networkMonitor),
        )
        advanceUntilIdle()

        assertEquals(ReadingMode.HORIZONTAL, viewModel.uiState.value.readingMode)
        viewModel.onRefreshClicked()
        assertTrue(viewModel.uiState.value.showWifiConfirmDialog)

        viewModel.onConfirmNonWifiRefresh()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showWifiConfirmDialog)
        assertEquals("2話の更新を反映しました", viewModel.uiState.value.statusMessage)
    }

    @Test
    fun `offline mode switch updates state and blocks refresh`() = runTest {
        val modeFlow = MutableStateFlow(ReadingMode.HORIZONTAL)
        val offlineFlow = MutableStateFlow(false)
        val settingsRepo = object : SettingsRepository {
            override fun observeReadingMode(): Flow<ReadingMode> = modeFlow
            override suspend fun setReadingMode(mode: ReadingMode) {
                modeFlow.value = mode
            }

            override fun observeOfflineMode(): Flow<Boolean> = offlineFlow
            override suspend fun setOfflineMode(enabled: Boolean) {
                offlineFlow.value = enabled
            }
        }
        var refreshCalled = false
        val novelRepo = object : NovelRepository {
            override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult = error("unused")
            override suspend fun getNovelDetail(ncode: String): NovelDetail = error("unused")
            override fun downloadEpisodes(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> = emptyFlow()
            override suspend fun deleteDownloadedEpisodes(ncode: String, episodeNumbers: List<Int>?) = Unit
            override suspend fun getEpisode(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override suspend fun updateEpisodeFromWeb(ncode: String, episodeNumber: Int, totalEpisodesHint: Int?, novelTypeHint: NovelType?): EpisodeDetail = error("unused")
            override fun refreshAllDownloadedNovels(): Flow<RefreshProgress> {
                refreshCalled = true
                return emptyFlow()
            }
        }
        val networkMonitor = object : NetworkMonitor {
            override fun isWifiConnected(): Boolean = true
            override fun isOnline(): Boolean = true
        }

        val viewModel = SettingsViewModel(
            observeReadingModeUseCase = ObserveReadingModeUseCase(settingsRepo),
            setReadingModeUseCase = SetReadingModeUseCase(settingsRepo),
            observeOfflineModeUseCase = ObserveOfflineModeUseCase(settingsRepo),
            setOfflineModeUseCase = SetOfflineModeUseCase(settingsRepo),
            refreshDownloadedNovelsUseCase = RefreshDownloadedNovelsUseCase(novelRepo),
            checkWifiConnectionUseCase = CheckWifiConnectionUseCase(networkMonitor),
        )
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isOfflineMode)

        viewModel.onOfflineModeChanged(true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isOfflineMode)

        viewModel.onRefreshClicked()
        advanceUntilIdle()
        assertFalse(refreshCalled)
        assertFalse(viewModel.uiState.value.showWifiConfirmDialog)
        assertEquals("オフラインモードがONのため更新できません", viewModel.uiState.value.statusMessage)
    }
}
