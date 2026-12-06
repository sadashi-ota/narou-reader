package io.github.sadashi.narou.reader.feature.episode

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.EpisodeUpdateStatus
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.ui.components.ErrorMessageView
import io.github.sadashi.narou.reader.core.ui.components.LoadingView
import io.github.sadashi.narou.reader.core.ui.reader.VerticalTextPager

@Composable
fun EpisodeRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EpisodeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.saveReadingBookmark()
    }

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.saveReadingBookmark()
        }
    }

    EpisodeScreen(
        uiState = uiState,
        onBackClick = {
            viewModel.saveReadingBookmark()
            onBackClick()
        },
        onRetry = { viewModel.loadEpisode() },
        onUpdateClick = viewModel::updateFromWeb,
        onDeleteClick = {
            viewModel.deleteDownloadedEpisode()
            onBackClick()
        },
        onPreviousEpisode = viewModel::onPreviousEpisode,
        onNextEpisode = viewModel::onNextEpisode,
        onPositionChanged = viewModel::updateReadingPosition,
        onStatusMessageShown = viewModel::clearStatusMessage,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeScreen(
    uiState: EpisodeUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onUpdateClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onPositionChanged: (paragraphIndex: Int, charOffset: Int) -> Unit,
    onStatusMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackBarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackBarHostState.showSnackbar(msg)
        onStatusMessageShown()
    }

    val episode = uiState.episode

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = episode?.episodeTitle ?: "第${uiState.episodeNumber}話",
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    if (episode?.isFromDatabase == true) {
                        IconButton(onClick = onDeleteClick) {
                            Icon(Icons.Default.Delete, contentDescription = "DBから削除")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackBarHostState) },
    ) { innerPadding ->
        when {
            uiState.isLoading -> LoadingView(modifier = Modifier.padding(innerPadding))
            uiState.errorMessage != null && episode == null -> {
                ErrorMessageView(
                    message = uiState.errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            episode != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    EpisodeMetaHeader(
                        episode = episode,
                        isUpdating = uiState.isUpdating,
                        onUpdateClick = onUpdateClick,
                    )
                    HorizontalDivider()

                    key(episode.episodeNumber, uiState.readingMode, uiState.restoreGeneration) {
                        when (uiState.readingMode) {
                            ReadingMode.HORIZONTAL -> {
                                HorizontalEpisodeBody(
                                    episode = episode,
                                    initialParagraphIndex = uiState.initialParagraphIndex,
                                    initialCharOffset = uiState.initialCharOffset,
                                    onPositionChanged = onPositionChanged,
                                    onPreviousEpisode = onPreviousEpisode,
                                    onNextEpisode = onNextEpisode,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            ReadingMode.VERTICAL -> {
                                val combinedParagraphs = remember(episode) {
                                    EpisodeParagraphMapper.buildCombinedParagraphs(episode)
                                }
                                VerticalTextPager(
                                    paragraphs = combinedParagraphs,
                                    hasPreviousEpisode = episode.hasPrevious,
                                    hasNextEpisode = episode.hasNext,
                                    onPreviousEpisode = onPreviousEpisode,
                                    onNextEpisode = onNextEpisode,
                                    initialParagraphIndex = uiState.initialParagraphIndex,
                                    initialCharOffset = uiState.initialCharOffset,
                                    onPagePositionChanged = onPositionChanged,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeMetaHeader(
    episode: EpisodeDetail,
    isUpdating: Boolean,
    onUpdateClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "${episode.novelTitle} / ${episode.author}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "${episode.episodeTitle}  (${episode.episodeNumber}/${episode.totalEpisodes})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (episode.updateStatus) {
                EpisodeUpdateStatus.LATEST -> {
                    AssistChip(onClick = {}, enabled = false, label = { Text("最新") })
                }

                EpisodeUpdateStatus.HAS_UPDATE -> {
                    SuggestionChip(
                        onClick = { if (!isUpdating) onUpdateClick() },
                        label = {
                            Text(if (isUpdating) "更新中..." else "更新あり（タップで更新）")
                        },
                    )
                }

                EpisodeUpdateStatus.ONLINE_ONLY -> {
                    AssistChip(onClick = {}, enabled = false, label = { Text("オンライン取得") })
                }

                EpisodeUpdateStatus.OFFLINE_UNCHECKED -> {
                    AssistChip(onClick = {}, enabled = false, label = { Text("DB保存済み") })
                }
            }
        }
    }
}

@Composable
private fun HorizontalEpisodeBody(
    episode: EpisodeDetail,
    initialParagraphIndex: Int,
    initialCharOffset: Int,
    onPositionChanged: (paragraphIndex: Int, charOffset: Int) -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialItemIndex = remember(episode, initialParagraphIndex) {
        EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, initialParagraphIndex)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialItemIndex)
    val paragraphTextLayouts = remember(episode.episodeNumber) {
        mutableStateMapOf<Int, TextLayoutResult>()
    }

    val bodyStartIndex = if (episode.prefaceParagraphs.isNotEmpty()) {
        episode.prefaceParagraphs.size + 3
    } else {
        0
    }
    val afterwordStartIndex = bodyStartIndex + episode.bodyParagraphs.size + 3

    LaunchedEffect(episode.episodeNumber, initialParagraphIndex, initialCharOffset) {
        if (initialCharOffset > 0 && EpisodeParagraphMapper.isTextParagraph(episode, initialParagraphIndex)) {
            val layoutResult = withTimeoutOrNull(500L) {
                snapshotFlow { paragraphTextLayouts[initialParagraphIndex] }
                    .filterNotNull()
                    .first()
            }
            if (layoutResult != null) {
                val safeOffset = initialCharOffset.coerceIn(0, layoutResult.layoutInput.text.length)
                val line = layoutResult.getLineForOffset(safeOffset)
                val lineTop = layoutResult.getLineTop(line).toInt().coerceAtLeast(0)
                if (lineTop > 0) {
                    listState.scrollToItem(initialItemIndex, lineTop)
                }
            }
        }
    }

    LaunchedEffect(listState, episode) {
        snapshotFlow {
            val firstIdx = listState.firstVisibleItemIndex
            val firstOffset = listState.firstVisibleItemScrollOffset
            val paraIdx = EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, firstIdx)
            val layout = paragraphTextLayouts[paraIdx]
            val charOff = if (layout != null && firstOffset > 0) {
                layout.getOffsetForPosition(Offset(0f, firstOffset.toFloat()))
                    .coerceIn(0, layout.layoutInput.text.length)
            } else {
                0
            }
            paraIdx to charOff
        }.collect { (paraIdx, charOff) ->
            onPositionChanged(paraIdx, charOff)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (episode.prefaceParagraphs.isNotEmpty()) {
                itemsIndexed(
                    items = episode.prefaceParagraphs,
                    key = { index, _ -> "preface_$index" },
                ) { index, line ->
                    Text(
                        text = line.ifEmpty { " " },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        onTextLayout = { paragraphTextLayouts[index] = it },
                    )
                }
                item(key = "preface_divider") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
            }

            itemsIndexed(
                items = episode.bodyParagraphs,
                key = { index, _ -> "body_$index" },
            ) { index, line ->
                Text(
                    text = line.ifEmpty { " " },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        lineHeight = 28.sp,
                    ),
                    onTextLayout = { paragraphTextLayouts[bodyStartIndex + index] = it },
                )
            }

            if (episode.afterwordParagraphs.isNotEmpty()) {
                item(key = "afterword_divider") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
                itemsIndexed(
                    items = episode.afterwordParagraphs,
                    key = { index, _ -> "afterword_$index" },
                ) { index, line ->
                    Text(
                        text = line.ifEmpty { " " },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        onTextLayout = { paragraphTextLayouts[afterwordStartIndex + index] = it },
                    )
                }
            }

            item(key = "episode_navigation_footer") {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (episode.hasPrevious) {
                        OutlinedButton(onClick = onPreviousEpisode) {
                            Text("前へ")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (episode.hasNext) {
                        Button(onClick = onNextEpisode) {
                            Text("次へ")
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
