package io.github.sadashi.narou.reader.usecase

import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToggleBookmarkUseCaseTest {
    @Test
    fun `requiresConfirmationToUnbookmark returns true only when bookmarked and has downloads`() = runTest {
        val repo = FakeBookmarkRepository(bookmarked = true, hasDownloads = true)
        val useCase = ToggleBookmarkUseCase(repo)
        assertTrue(useCase.requiresConfirmationToUnbookmark("n1234ab"))

        repo.hasDownloads = false
        assertFalse(useCase.requiresConfirmationToUnbookmark("n1234ab"))

        repo.bookmarked = false
        repo.hasDownloads = true
        assertFalse(useCase.requiresConfirmationToUnbookmark("n1234ab"))
    }
}

private class FakeBookmarkRepository(
    var bookmarked: Boolean,
    var hasDownloads: Boolean,
) : BookmarkRepository {
    override fun observeBookmarkedNovels(): Flow<List<NovelSummary>> = MutableStateFlow(emptyList())
    override fun observeIsBookmarked(ncode: String): Flow<Boolean> = MutableStateFlow(bookmarked)
    override fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> = MutableStateFlow(emptySet())
    override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> = MutableStateFlow(null)
    override suspend fun isBookmarked(ncode: String): Boolean = bookmarked
    override suspend fun hasDownloadedEpisodes(ncode: String): Boolean = hasDownloads
    override suspend fun bookmarkNovel(novelDetail: NovelDetail, lastViewedAt: Long?) {
        bookmarked = true
    }

    override suspend fun updateLastViewedAt(ncode: String, viewedAt: Long) = Unit

    override suspend fun unbookmarkNovel(ncode: String) {
        bookmarked = false
        hasDownloads = false
    }

    override suspend fun getReadingBookmark(ncode: String): ReadingBookmark? = null
    override suspend fun saveReadingBookmark(
        ncode: String,
        episodeNumber: Int,
        paragraphIndex: Int,
        charOffset: Int,
    ) = Unit
}
