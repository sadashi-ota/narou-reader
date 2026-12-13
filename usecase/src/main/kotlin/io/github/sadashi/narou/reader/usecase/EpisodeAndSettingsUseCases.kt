package io.github.sadashi.narou.reader.usecase

import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.usecase.repository.BookmarkRepository
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import io.github.sadashi.narou.reader.usecase.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class DownloadEpisodesUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    operator fun invoke(ncode: String, episodeNumbers: List<Int>): Flow<DownloadProgress> =
        novelRepository.downloadEpisodes(ncode = ncode, episodeNumbers = episodeNumbers)
}

class DeleteDownloadedEpisodesUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    suspend operator fun invoke(ncode: String, episodeNumbers: List<Int>? = null) {
        novelRepository.deleteDownloadedEpisodes(ncode = ncode, episodeNumbers = episodeNumbers)
    }
}

class GetEpisodeUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    suspend operator fun invoke(
        ncode: String,
        episodeNumber: Int,
        totalEpisodesHint: Int? = null,
        novelTypeHint: NovelType? = null,
    ): EpisodeDetail = novelRepository.getEpisode(
        ncode = ncode,
        episodeNumber = episodeNumber,
        totalEpisodesHint = totalEpisodesHint,
        novelTypeHint = novelTypeHint,
    )
}

class UpdateEpisodeFromWebUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    suspend operator fun invoke(
        ncode: String,
        episodeNumber: Int,
        totalEpisodesHint: Int? = null,
        novelTypeHint: NovelType? = null,
    ): EpisodeDetail = novelRepository.updateEpisodeFromWeb(
        ncode = ncode,
        episodeNumber = episodeNumber,
        totalEpisodesHint = totalEpisodesHint,
        novelTypeHint = novelTypeHint,
    )
}

class RefreshDownloadedNovelsUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    operator fun invoke(): Flow<RefreshProgress> =
        novelRepository.refreshAllDownloadedNovels()
}

class ObserveReadingModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    operator fun invoke(): Flow<ReadingMode> = settingsRepository.observeReadingMode()
}

class SetReadingModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(mode: ReadingMode) = settingsRepository.setReadingMode(mode)
}

class ObserveOfflineModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    operator fun invoke(): Flow<Boolean> = settingsRepository.observeOfflineMode()
}

class SetOfflineModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    suspend operator fun invoke(enabled: Boolean) = settingsRepository.setOfflineMode(enabled)
}

class GetReadingBookmarkUseCase @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
) {
    suspend operator fun invoke(ncode: String): ReadingBookmark? =
        bookmarkRepository.getReadingBookmark(ncode)
}

class SaveReadingBookmarkUseCase @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
) {
    suspend operator fun invoke(
        ncode: String,
        episodeNumber: Int,
        paragraphIndex: Int,
        charOffset: Int,
    ) {
        bookmarkRepository.saveReadingBookmark(
            ncode = ncode,
            episodeNumber = episodeNumber,
            paragraphIndex = paragraphIndex,
            charOffset = charOffset,
        )
    }
}
