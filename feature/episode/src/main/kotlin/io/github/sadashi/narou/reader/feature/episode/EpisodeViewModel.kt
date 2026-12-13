package io.github.sadashi.narou.reader.feature.episode

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.sadashi.narou.reader.core.common.ApplicationScope
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.usecase.DeleteDownloadedEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.GetEpisodeUseCase
import io.github.sadashi.narou.reader.usecase.GetReadingBookmarkUseCase
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.ObserveReadingModeUseCase
import io.github.sadashi.narou.reader.usecase.SaveReadingBookmarkUseCase
import io.github.sadashi.narou.reader.usecase.UpdateEpisodeFromWebUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EpisodeUiState(
    val ncode: String = "",
    val episodeNumber: Int = 1,
    val totalEpisodesHint: Int = 1,
    val novelTypeHint: NovelType = NovelType.SERIALIZED,
    val episode: EpisodeDetail? = null,
    val readingMode: ReadingMode = ReadingMode.HORIZONTAL,
    val initialParagraphIndex: Int = 0,
    val initialCharOffset: Int = 0,
    val restoreGeneration: Int = 0,
    val isLoading: Boolean = true,
    val isUpdating: Boolean = false,
    val isOfflineMode: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)

@HiltViewModel
class EpisodeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getEpisodeUseCase: GetEpisodeUseCase,
    private val updateEpisodeFromWebUseCase: UpdateEpisodeFromWebUseCase,
    private val deleteDownloadedEpisodesUseCase: DeleteDownloadedEpisodesUseCase,
    private val getReadingBookmarkUseCase: GetReadingBookmarkUseCase,
    private val saveReadingBookmarkUseCase: SaveReadingBookmarkUseCase,
    @param:ApplicationScope private val saveScope: CoroutineScope,
    observeReadingModeUseCase: ObserveReadingModeUseCase,
    observeOfflineModeUseCase: ObserveOfflineModeUseCase,
) : ViewModel() {

    private data class SavedPosition(
        val episodeNumber: Int,
        val paragraphIndex: Int,
        val charOffset: Int,
    )

    private val ncode: String = checkNotNull(savedStateHandle["ncode"])
    private val initialEpisodeNumber: Int = savedStateHandle["episodeNumber"] ?: 1
    private val totalEpisodesHint: Int = savedStateHandle["totalEpisodes"] ?: initialEpisodeNumber
    private val novelTypeHint: NovelType = savedStateHandle.get<String>("novelType")
        ?.let { name -> NovelType.entries.firstOrNull { it.name == name } }
        ?: NovelType.SERIALIZED
    private val restoreBookmarkOnInitialLoad: Boolean = savedStateHandle["restoreBookmark"] ?: false

    private var currentParagraphIndex: Int = 0
    private var currentCharOffset: Int = 0
    private var lastSavedPosition: SavedPosition? = null

    private val _uiState = MutableStateFlow(
        EpisodeUiState(
            ncode = ncode,
            episodeNumber = initialEpisodeNumber,
            totalEpisodesHint = totalEpisodesHint,
            novelTypeHint = novelTypeHint,
        ),
    )
    val uiState: StateFlow<EpisodeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeReadingModeUseCase().collect { mode ->
                _uiState.update { it.copy(readingMode = mode) }
            }
        }
        viewModelScope.launch {
            observeOfflineModeUseCase().collect { enabled ->
                _uiState.update { it.copy(isOfflineMode = enabled) }
            }
        }
        loadEpisode(
            episodeNumber = initialEpisodeNumber,
            shouldRestoreBookmark = restoreBookmarkOnInitialLoad,
        )
    }

    fun loadEpisode(
        episodeNumber: Int = _uiState.value.episodeNumber,
        shouldRestoreBookmark: Boolean = false,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    episodeNumber = episodeNumber,
                    isLoading = true,
                    errorMessage = null,
                )
            }
            runCatching {
                val bookmark = if (shouldRestoreBookmark) {
                    getReadingBookmarkUseCase(ncode)
                } else {
                    null
                }
                val detail = getEpisodeUseCase(
                    ncode = ncode,
                    episodeNumber = episodeNumber,
                    totalEpisodesHint = totalEpisodesHint,
                    novelTypeHint = novelTypeHint,
                )
                detail to bookmark
            }.onSuccess { (detail, bookmark) ->
                val (initParagraph, initChar) = if (
                    shouldRestoreBookmark &&
                    bookmark != null &&
                    bookmark.episodeNumber == detail.episodeNumber
                ) {
                    bookmark.paragraphIndex.coerceAtLeast(0) to bookmark.charOffset.coerceAtLeast(0)
                } else {
                    0 to 0
                }
                currentParagraphIndex = initParagraph
                currentCharOffset = initChar
                _uiState.update {
                    it.copy(
                        episode = detail,
                        episodeNumber = detail.episodeNumber,
                        initialParagraphIndex = initParagraph,
                        initialCharOffset = initChar,
                        restoreGeneration = it.restoreGeneration + 1,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        episode = null, // エラー時は古いエピソードをクリアしてエラー画面を表示する
                        errorMessage = error.message ?: "エピソードの取得に失敗しました",
                    )
                }
            }
        }
    }

    fun updateFromWeb() {
        val current = _uiState.value
        if (current.isUpdating) return
        if (current.isOfflineMode) {
            _uiState.update { it.copy(statusMessage = "オフラインモードがONのため更新できません") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdating = true) }
            runCatching {
                updateEpisodeFromWebUseCase(
                    ncode = ncode,
                    episodeNumber = current.episodeNumber,
                    totalEpisodesHint = totalEpisodesHint,
                    novelTypeHint = novelTypeHint,
                )
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        episode = updated,
                        isUpdating = false,
                        statusMessage = "最新の内容に更新しました",
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isUpdating = false,
                        statusMessage = error.message ?: "更新に失敗しました",
                    )
                }
            }
        }
    }

    fun deleteDownloadedEpisode() {
        val current = _uiState.value
        if (current.episode?.isFromDatabase != true) return
        viewModelScope.launch {
            deleteDownloadedEpisodesUseCase(ncode, listOf(current.episodeNumber))
            _uiState.update {
                it.copy(statusMessage = "ダウンロード済みエピソードを削除しました")
            }
        }
    }

    fun updateReadingPosition(paragraphIndex: Int, charOffset: Int) {
        currentParagraphIndex = paragraphIndex.coerceAtLeast(0)
        currentCharOffset = charOffset.coerceAtLeast(0)
    }

    fun saveReadingBookmark() {
        val loadedEpisode = _uiState.value.episode ?: return
        val position = SavedPosition(
            episodeNumber = loadedEpisode.episodeNumber,
            paragraphIndex = currentParagraphIndex,
            charOffset = currentCharOffset,
        )
        if (lastSavedPosition == position) return
        lastSavedPosition = position
        saveScope.launch {
            runCatching {
                saveReadingBookmarkUseCase(
                    ncode = ncode,
                    episodeNumber = position.episodeNumber,
                    paragraphIndex = position.paragraphIndex,
                    charOffset = position.charOffset,
                )
            }.onFailure {
                if (lastSavedPosition == position) {
                    lastSavedPosition = null
                }
            }
        }
    }

    fun onPreviousEpisode() {
        val currentState = _uiState.value
        if (currentState.isLoading) return
        val current = currentState.episode ?: return
        if (current.hasPrevious) {
            saveReadingBookmark()
            loadEpisode(current.episodeNumber - 1)
        }
    }

    fun onNextEpisode() {
        val currentState = _uiState.value
        if (currentState.isLoading) return
        val current = currentState.episode ?: return
        if (current.hasNext) {
            saveReadingBookmark()
            loadEpisode(current.episodeNumber + 1)
        }
    }

    fun onDeleteAndNextEpisode() {
        val currentState = _uiState.value
        if (currentState.isLoading) return
        val current = currentState.episode ?: return
        if (!current.isFromDatabase || !current.hasNext) return
        saveReadingBookmark()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            runCatching {
                deleteDownloadedEpisodesUseCase(ncode, listOf(current.episodeNumber))
            }.onSuccess {
                _uiState.update {
                    it.copy(statusMessage = "ダウンロード済みエピソードを削除しました")
                }
                loadEpisode(current.episodeNumber + 1)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = error.message ?: "削除に失敗しました",
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        saveReadingBookmark()
        super.onCleared()
    }
}
