package io.github.sadashi.narou.reader.feature.episode

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.usecase.DeleteDownloadedEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.GetEpisodeUseCase
import io.github.sadashi.narou.reader.usecase.ObserveReadingModeUseCase
import io.github.sadashi.narou.reader.usecase.UpdateEpisodeFromWebUseCase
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
    val isLoading: Boolean = true,
    val isUpdating: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)

@HiltViewModel
class EpisodeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getEpisodeUseCase: GetEpisodeUseCase,
    private val updateEpisodeFromWebUseCase: UpdateEpisodeFromWebUseCase,
    private val deleteDownloadedEpisodesUseCase: DeleteDownloadedEpisodesUseCase,
    observeReadingModeUseCase: ObserveReadingModeUseCase,
) : ViewModel() {

    private val ncode: String = checkNotNull(savedStateHandle["ncode"])
    private val initialEpisodeNumber: Int = savedStateHandle["episodeNumber"] ?: 1
    private val totalEpisodesHint: Int = savedStateHandle["totalEpisodes"] ?: initialEpisodeNumber
    private val novelTypeHint: NovelType = savedStateHandle.get<String>("novelType")
        ?.let { name -> NovelType.entries.firstOrNull { it.name == name } }
        ?: NovelType.SERIALIZED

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
        loadEpisode(initialEpisodeNumber)
    }

    fun loadEpisode(episodeNumber: Int = _uiState.value.episodeNumber) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    episodeNumber = episodeNumber,
                    isLoading = true,
                    errorMessage = null,
                )
            }
            runCatching {
                getEpisodeUseCase(
                    ncode = ncode,
                    episodeNumber = episodeNumber,
                    totalEpisodesHint = totalEpisodesHint,
                    novelTypeHint = novelTypeHint,
                )
            }.onSuccess { detail ->
                _uiState.update {
                    it.copy(
                        episode = detail,
                        episodeNumber = detail.episodeNumber,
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
            loadEpisode(current.episodeNumber)
        }
    }

    fun onPreviousEpisode() {
        val current = _uiState.value.episode ?: return
        if (current.hasPrevious) {
            loadEpisode(current.episodeNumber - 1)
        }
    }

    fun onNextEpisode() {
        val current = _uiState.value.episode ?: return
        if (current.hasNext) {
            loadEpisode(current.episodeNumber + 1)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
