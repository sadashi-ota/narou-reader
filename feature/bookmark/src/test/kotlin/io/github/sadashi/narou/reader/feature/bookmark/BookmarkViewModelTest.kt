package io.github.sadashi.narou.reader.feature.bookmark

import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.usecase.ObserveBookmarksUseCase
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarkViewModelTest {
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
    fun `uiState emits bookmarked novels from repository`() = runTest {
        val novelsFlow = MutableStateFlow(
            listOf(
                NovelSummary("n1234ab", "ブックマーク小説", "作者", "恋愛", NovelType.SERIALIZED, "2026/11/28 10:00"),
            ),
        )
        val repo = object : BookmarkRepository {
            override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> = novelsFlow
            override fun observeIsBookmarked(ncode: String): Flow<Boolean> = emptyFlow()
            override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> = emptyFlow()
            override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> = emptyFlow()
            override suspend fun isBookmarked(ncode: String): Boolean = true
            override suspend fun hasDownloadedEpisodes(ncode: String): Boolean = false
            override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) = Unit
            override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) = Unit
            override suspend fun unbookmarkNovel(ncode: String) = Unit
            override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? = null
            override suspend fun saveReadingBookmark(
                ncode: String,
                episodeNumber: Int,
                paragraphIndex: Int,
                charOffset: Int,
            ) = Unit
        }

        val viewModel = BookmarkViewModel(ObserveBookmarksUseCase(repo))
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(1, viewModel.uiState.value.novels.size)
        assertEquals("ブックマーク小説", viewModel.uiState.value.novels.first().title)
        job.cancel()
    }
}
