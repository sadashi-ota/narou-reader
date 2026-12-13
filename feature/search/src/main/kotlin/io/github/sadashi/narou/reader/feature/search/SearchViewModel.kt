package io.github.sadashi.narou.reader.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.usecase.ObserveOfflineModeUseCase
import io.github.sadashi.narou.reader.usecase.SearchNovelsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val novels: List<NovelSummary> = emptyList(),
    val totalCount: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val isOfflineMode: Boolean = false,
    val errorMessage: String? = null,
) {
    val canLoadMore: Boolean
        get() = novels.size < totalCount && !isLoading && !isLoadingMore && !isOfflineMode
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchNovelsUseCase: SearchNovelsUseCase,
    observeOfflineModeUseCase: ObserveOfflineModeUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeOfflineModeUseCase().collect { enabled ->
                _uiState.update { it.copy(isOfflineMode = enabled) }
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun search() {
        if (_uiState.value.isOfflineMode) {
            _uiState.update { it.copy(errorMessage = "オフラインモードがONのため検索できません") }
            return
        }
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "検索ワードを入力してください") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    hasSearched = true,
                )
            }
            runCatching {
                searchNovelsUseCase(query = currentQuery, start = 1, limit = PAGE_SIZE)
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        novels = result.novels,
                        totalCount = result.totalCount,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "検索に失敗しました",
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isOfflineMode) {
            _uiState.update { it.copy(errorMessage = "オフラインモードがONのため追加読み込みできません") }
            return
        }
        if (!state.canLoadMore) return
        val nextStart = state.novels.size + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            runCatching {
                searchNovelsUseCase(
                    query = state.query.trim(),
                    start = nextStart,
                    limit = PAGE_SIZE,
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        novels = (it.novels + result.novels).distinctBy { novel -> novel.ncode },
                        totalCount = result.totalCount,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        errorMessage = error.message ?: "追加読み込みに失敗しました",
                    )
                }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
