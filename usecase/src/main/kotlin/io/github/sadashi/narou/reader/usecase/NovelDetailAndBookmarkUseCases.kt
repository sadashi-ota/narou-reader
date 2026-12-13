package io.github.sadashi.narou.reader.usecase

import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetNovelDetailUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    suspend operator fun invoke(ncode: String): NovelDetail =
        novelRepository.getNovelDetail(ncode)
}

class ObserveBookmarksUseCase @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
) {
    operator fun invoke(): Flow<List<NovelSummary>> =
        bookmarkRepository.observeBookmarkedNovels()
}

class ObserveNovelLocalStatusUseCase @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
) {
    fun observeIsBookmarked(ncode: String): Flow<Boolean> =
        bookmarkRepository.observeIsBookmarked(ncode)

    fun observeDownloadedEpisodeNumbers(ncode: String): Flow<Set<Int>> =
        bookmarkRepository.observeDownloadedEpisodeNumbers(ncode)

    fun observeReadingBookmark(ncode: String): Flow<ReadingBookmark?> =
        bookmarkRepository.observeReadingBookmark(ncode)
}

class ToggleBookmarkUseCase @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
) {
    suspend fun requiresConfirmationToUnbookmark(ncode: String): Boolean =
        bookmarkRepository.isBookmarked(ncode) && bookmarkRepository.hasDownloadedEpisodes(ncode)

    suspend fun bookmark(novelDetail: NovelDetail, lastViewedAt: Long? = null) {
        bookmarkRepository.bookmarkNovel(novelDetail, lastViewedAt = lastViewedAt)
    }

    suspend fun unbookmark(ncode: String) {
        bookmarkRepository.unbookmarkNovel(ncode)
    }
}

class RecordNovelViewedUseCase @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
) {
    suspend operator fun invoke(ncode: String, viewedAt: Long = System.currentTimeMillis()) {
        bookmarkRepository.updateLastViewedAt(ncode, viewedAt)
    }
}
