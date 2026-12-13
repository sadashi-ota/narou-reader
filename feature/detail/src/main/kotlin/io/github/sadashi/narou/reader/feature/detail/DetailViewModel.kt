package io.github.sadashi.narou.reader.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.sadashi.narou.reader.core.model.DownloadProgress
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.usecase.CheckWifiConnectionUseCase
import io.github.sadashi.narou.reader.usecase.DeleteDownloadedEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.DownloadEpisodesUseCase
import io.github.sadashi.narou.reader.usecase.GetNovelDetailUseCase
import io.github.sadashi.narou.reader.usecase.ObserveNovelLocalStatusUseCase
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.RecordNovelViewedUseCase
import io.github.sadashi.narou.reader.usecase.ToggleBookmarkUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailUiState(
    val ncode: String = "",
    val novelDetail: NovelDetail? = null,
    val readingBookmark: ReadingBookmark? = null,
    val isLoading: Boolean = true,
    val isOfflineMode: Boolean = false,
    val errorMessage: String? = null,
    val showUnbookmarkConfirmDialog: Boolean = false,
    val showDownloadRangeDialog: Boolean = false,
    val showWifiConfirmDialog: Boolean = false,
    val pendingDownloadEpisodes: List<Int> = emptyList(),
    val showDeleteDialog: Boolean = false,
    val downloadProgress: DownloadProgress? = null,
    val isDownloading: Boolean = false,
    val statusMessage: String? = null,
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getNovelDetailUseCase: GetNovelDetailUseCase,
    private val toggleBookmarkUseCase: ToggleBookmarkUseCase,
    private val downloadEpisodesUseCase: DownloadEpisodesUseCase,
    private val deleteDownloadedEpisodesUseCase: DeleteDownloadedEpisodesUseCase,
    private val observeNovelLocalStatusUseCase: ObserveNovelLocalStatusUseCase,
    private val checkWifiConnectionUseCase: CheckWifiConnectionUseCase,
    private val recordNovelViewedUseCase: RecordNovelViewedUseCase,
    observeOfflineModeUseCase: ObserveOfflineModeUseCase,
) : ViewModel() {

    private val ncode: String = checkNotNull(savedStateHandle["ncode"])
    private val openedAt: Long = System.currentTimeMillis()

    private val _uiState = MutableStateFlow(DetailUiState(ncode = ncode))
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    init {
        observeOfflineMode(observeOfflineModeUseCase)
        observeLocalStatus()
        recordNovelViewed()
        loadDetail()
    }

    private fun observeOfflineMode(observeOfflineModeUseCase: ObserveOfflineModeUseCase) {
        viewModelScope.launch {
            observeOfflineModeUseCase().collect { enabled ->
                _uiState.update { state ->
                    state.copy(
                        isOfflineMode = enabled,
                        showDownloadRangeDialog = if (enabled) false else state.showDownloadRangeDialog,
                        showWifiConfirmDialog = if (enabled) false else state.showWifiConfirmDialog,
                        pendingDownloadEpisodes = if (enabled) emptyList() else state.pendingDownloadEpisodes,
                    )
                }
            }
        }
    }

    private fun recordNovelViewed() {
        viewModelScope.launch {
            recordNovelViewedUseCase(ncode, openedAt)
        }
    }

    private fun observeLocalStatus() {
        viewModelScope.launch {
            combine(
                observeNovelLocalStatusUseCase.observeIsBookmarked(ncode),
                observeNovelLocalStatusUseCase.observeDownloadedEpisodeNumbers(ncode),
                observeNovelLocalStatusUseCase.observeReadingBookmark(ncode),
            ) { isBookmarked, downloadedNumbers, readingBookmark ->
                Triple(isBookmarked, downloadedNumbers, readingBookmark)
            }.collect { (isBookmarked, downloadedNumbers, readingBookmark) ->
                _uiState.update { state ->
                    val effectiveReadingBookmark = if (isBookmarked) readingBookmark else null
                    val detail = state.novelDetail
                    if (detail == null) {
                        state.copy(readingBookmark = effectiveReadingBookmark)
                    } else {
                        val updatedEpisodes = detail.episodes.map { ep ->
                            val isDl = ep.episodeNumber in downloadedNumbers
                            ep.copy(
                                isDownloaded = isDl,
                                hasUpdate = if (isDl) ep.hasUpdate else false,
                            )
                        }
                        state.copy(
                            readingBookmark = effectiveReadingBookmark,
                            novelDetail = detail.copy(
                                isBookmarked = isBookmarked,
                                downloadedEpisodeCount = downloadedNumbers.size,
                                episodes = updatedEpisodes,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun loadDetail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                getNovelDetailUseCase(ncode)
            }.onSuccess { detail ->
                _uiState.update {
                    it.copy(
                        novelDetail = detail,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "小説詳細の取得に失敗しました",
                    )
                }
            }
        }
    }

    fun onBookmarkClick() {
        val detail = _uiState.value.novelDetail ?: return
        viewModelScope.launch {
            if (detail.isBookmarked) {
                if (toggleBookmarkUseCase.requiresConfirmationToUnbookmark(detail.ncode)) {
                    _uiState.update { it.copy(showUnbookmarkConfirmDialog = true) }
                } else {
                    toggleBookmarkUseCase.unbookmark(detail.ncode)
                    _uiState.update { it.copy(statusMessage = "ブックマークを解除しました") }
                }
            } else {
                toggleBookmarkUseCase.bookmark(detail, lastViewedAt = openedAt)
                _uiState.update { it.copy(statusMessage = "ブックマークに追加しました") }
            }
        }
    }

    fun onConfirmUnbookmark() {
        val detail = _uiState.value.novelDetail ?: return
        _uiState.update { it.copy(showUnbookmarkConfirmDialog = false) }
        viewModelScope.launch {
            toggleBookmarkUseCase.unbookmark(detail.ncode)
            _uiState.update {
                it.copy(statusMessage = "ブックマークとダウンロード済みエピソードを削除しました")
            }
        }
    }

    fun onDismissUnbookmarkDialog() {
        _uiState.update { it.copy(showUnbookmarkConfirmDialog = false) }
    }

    fun onDownloadButtonClick() {
        val detail = _uiState.value.novelDetail ?: return
        if (_uiState.value.isOfflineMode) {
            _uiState.update { it.copy(statusMessage = "オフラインモードがONのためダウンロードできません") }
            return
        }
        if (!detail.isBookmarked || _uiState.value.isDownloading) return
        _uiState.update { it.copy(showDownloadRangeDialog = true) }
    }

    fun onDismissDownloadRangeDialog() {
        _uiState.update { it.copy(showDownloadRangeDialog = false) }
    }

    fun onDownloadAllSelected() {
        val detail = _uiState.value.novelDetail ?: return
        val targets = detail.episodes.map { it.episodeNumber }
        prepareDownload(targets)
    }

    fun onDownloadRangeSelected(startEpisode: Int, endEpisode: Int) {
        val detail = _uiState.value.novelDetail ?: return
        val from = minOf(startEpisode, endEpisode)
        val to = maxOf(startEpisode, endEpisode)
        val targets = detail.episodes
            .map { it.episodeNumber }
            .filter { it in from..to }
        prepareDownload(targets)
    }

    private fun prepareDownload(targets: List<Int>) {
        if (_uiState.value.isOfflineMode) {
            _uiState.update {
                it.copy(
                    showDownloadRangeDialog = false,
                    statusMessage = "オフラインモードがONのためダウンロードできません",
                )
            }
            return
        }
        if (targets.isEmpty()) {
            _uiState.update {
                it.copy(
                    showDownloadRangeDialog = false,
                    statusMessage = "ダウンロード対象のエピソードがありません",
                )
            }
            return
        }
        if (checkWifiConnectionUseCase.isWifiConnected()) {
            _uiState.update { it.copy(showDownloadRangeDialog = false) }
            startDownload(targets)
        } else {
            _uiState.update {
                it.copy(
                    showDownloadRangeDialog = false,
                    showWifiConfirmDialog = true,
                    pendingDownloadEpisodes = targets,
                )
            }
        }
    }

    fun onConfirmNonWifiDownload() {
        val targets = _uiState.value.pendingDownloadEpisodes
        _uiState.update {
            it.copy(showWifiConfirmDialog = false, pendingDownloadEpisodes = emptyList())
        }
        if (_uiState.value.isOfflineMode) {
            _uiState.update { it.copy(statusMessage = "オフラインモードがONのためダウンロードできません") }
            return
        }
        if (targets.isNotEmpty()) {
            startDownload(targets)
        }
    }

    fun onDismissWifiDialog() {
        _uiState.update {
            it.copy(showWifiConfirmDialog = false, pendingDownloadEpisodes = emptyList())
        }
    }

    private fun startDownload(targets: List<Int>) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = DownloadProgress(0, targets.size, targets.first()),
                )
            }
            var succeeded = true
            downloadEpisodesUseCase(ncode, targets)
                .catch { error ->
                    succeeded = false
                    _uiState.update {
                        it.copy(
                            isDownloading = false,
                            downloadProgress = null,
                            statusMessage = error.message ?: "ダウンロードに失敗しました",
                        )
                    }
                }
                .collect { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }

            if (succeeded) {
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = null,
                        statusMessage = "${targets.size}話のダウンロードが完了しました",
                    )
                }
            }
        }
    }

    fun onDeleteButtonClick() {
        val detail = _uiState.value.novelDetail ?: return
        if (detail.episodes.none { it.isDownloaded }) return
        _uiState.update { it.copy(showDeleteDialog = true) }
    }

    fun onDismissDeleteDialog() {
        _uiState.update { it.copy(showDeleteDialog = false) }
    }

    fun onDeleteAllEpisodes() {
        _uiState.update { it.copy(showDeleteDialog = false) }
        viewModelScope.launch {
            deleteDownloadedEpisodesUseCase(ncode, null)
            _uiState.update { it.copy(statusMessage = "ダウンロード済みエピソードをすべて削除しました") }
        }
    }

    fun onDeleteSelectedEpisodes(episodeNumbers: List<Int>) {
        _uiState.update { it.copy(showDeleteDialog = false) }
        if (episodeNumbers.isEmpty()) return
        viewModelScope.launch {
            deleteDownloadedEpisodesUseCase(ncode, episodeNumbers)
            _uiState.update {
                it.copy(statusMessage = "${episodeNumbers.size}話のダウンロードを削除しました")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
