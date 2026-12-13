package io.github.sadashi.narou.reader.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.model.RefreshProgress
import io.github.sadashi.narou.reader.usecase.CheckWifiConnectionUseCase
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.ObserveReadingModeUseCase
import io.github.sadashi.narou.reader.usecase.RefreshDownloadedNovelsUseCase
import io.github.sadashi.narou.reader.usecase.SetOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.SetReadingModeUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val readingMode: ReadingMode = ReadingMode.HORIZONTAL,
    val isOfflineMode: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshProgress: RefreshProgress? = null,
    val showWifiConfirmDialog: Boolean = false,
    val statusMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    observeReadingModeUseCase: ObserveReadingModeUseCase,
    private val setReadingModeUseCase: SetReadingModeUseCase,
    observeOfflineModeUseCase: ObserveOfflineModeUseCase,
    private val setOfflineModeUseCase: SetOfflineModeUseCase,
    private val refreshDownloadedNovelsUseCase: RefreshDownloadedNovelsUseCase,
    private val checkWifiConnectionUseCase: CheckWifiConnectionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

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
    }

    fun onReadingModeSelected(mode: ReadingMode) {
        viewModelScope.launch {
            setReadingModeUseCase(mode)
        }
    }

    fun onOfflineModeChanged(enabled: Boolean) {
        if (enabled) {
            _uiState.update { it.copy(showWifiConfirmDialog = false) }
        }
        viewModelScope.launch {
            setOfflineModeUseCase(enabled)
        }
    }

    fun onRefreshClicked() {
        if (_uiState.value.isRefreshing) return
        if (_uiState.value.isOfflineMode) {
            _uiState.update { it.copy(statusMessage = "オフラインモードがONのため更新できません") }
            return
        }
        if (checkWifiConnectionUseCase.isWifiConnected()) {
            startRefresh()
        } else {
            _uiState.update { it.copy(showWifiConfirmDialog = true) }
        }
    }

    fun onConfirmNonWifiRefresh() {
        _uiState.update { it.copy(showWifiConfirmDialog = false) }
        if (_uiState.value.isOfflineMode) {
            _uiState.update { it.copy(statusMessage = "オフラインモードがONのため更新できません") }
            return
        }
        startRefresh()
    }

    fun onDismissWifiDialog() {
        _uiState.update { it.copy(showWifiConfirmDialog = false) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun startRefresh() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    refreshProgress = null,
                    statusMessage = null,
                )
            }
            var latestProgress: RefreshProgress? = null
            refreshDownloadedNovelsUseCase()
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            refreshProgress = null,
                            statusMessage = error.message ?: "更新に失敗しました",
                        )
                    }
                }
                .collect { progress ->
                    latestProgress = progress
                    _uiState.update { it.copy(refreshProgress = progress) }
                }

            val finalProgress = latestProgress
            if (_uiState.value.isRefreshing) {
                val message = when {
                    finalProgress == null || finalProgress.totalNovels == 0 ->
                        "ダウンロード済みの小説はありません"
                    finalProgress.updatedEpisodesCount == 0 ->
                        "すべて最新です（確認作品数: ${finalProgress.totalNovels}）"
                    else ->
                        "${finalProgress.updatedEpisodesCount}話の更新を反映しました"
                }
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        refreshProgress = null,
                        statusMessage = message,
                    )
                }
            }
        }
    }
}
