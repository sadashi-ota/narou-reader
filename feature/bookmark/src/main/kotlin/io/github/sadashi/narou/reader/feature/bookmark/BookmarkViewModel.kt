package io.github.sadashi.narou.reader.feature.bookmark

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.usecase.ObserveBookmarksUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class BookmarkUiState(
    val novels: List<NovelSummary> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class BookmarkViewModel @Inject constructor(
    observeBookmarksUseCase: ObserveBookmarksUseCase,
) : ViewModel() {

    val uiState: StateFlow<BookmarkUiState> = observeBookmarksUseCase()
        .map { novels ->
            BookmarkUiState(novels = novels, isLoading = false)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = BookmarkUiState(isLoading = true),
        )
}
