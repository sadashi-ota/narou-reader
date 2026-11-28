package io.github.sadashi.narou.reader.feature.episode

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.EpisodeUpdateStatus
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.ui.components.ErrorMessageView
import io.github.sadashi.narou.reader.core.ui.components.LoadingView
import io.github.sadashi.narou.reader.core.ui.reader.VerticalTextPager
import kotlinx.coroutines.launch

@Composable
fun EpisodeRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EpisodeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    EpisodeScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onRetry = { viewModel.loadEpisode() },
        onUpdateClick = viewModel::updateFromWeb,
        onDeleteClick = viewModel::deleteDownloadedEpisode,
        onPreviousEpisode = viewModel::onPreviousEpisode,
        onNextEpisode = viewModel::onNextEpisode,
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
    onStatusMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                        onDeleteClick = onDeleteClick,
                    )
                    HorizontalDivider()

                    when (uiState.readingMode) {
                        ReadingMode.HORIZONTAL -> {
                            HorizontalEpisodeBody(
                                episode = episode,
                                onPreviousEpisode = onPreviousEpisode,
                                onNextEpisode = onNextEpisode,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        ReadingMode.VERTICAL -> {
                            val combinedParagraphs = remember(episode) {
                                buildList {
                                    if (episode.prefaceParagraphs.isNotEmpty()) {
                                        addAll(episode.prefaceParagraphs)
                                        add("")
                                        add("―――")
                                        add("")
                                    }
                                    addAll(episode.bodyParagraphs)
                                    if (episode.afterwordParagraphs.isNotEmpty()) {
                                        add("")
                                        add("―――")
                                        add("")
                                        addAll(episode.afterwordParagraphs)
                                    }
                                }
                            }
                            VerticalTextPager(
                                paragraphs = combinedParagraphs,
                                hasPreviousEpisode = episode.hasPrevious,
                                hasNextEpisode = episode.hasNext,
                                onPreviousEpisode = onPreviousEpisode,
                                onNextEpisode = onNextEpisode,
                                modifier = Modifier.weight(1f),
                            )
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
    onDeleteClick: () -> Unit,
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
            text = "${episode.episodeNumber}話 (${episode.episodeNumber}/${episode.totalEpisodes})  ${episode.episodeTitle}",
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

            if (episode.isFromDatabase) {
                OutlinedButton(
                    onClick = onDeleteClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("削除")
                }
            }
        }
    }
}

@Composable
private fun HorizontalEpisodeBody(
    episode: EpisodeDetail,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(episode.episodeNumber) {
        listState.scrollToItem(0)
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
                ) { _, line ->
                    Text(
                        text = line.ifEmpty { " " },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item(key = "preface_divider") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
            }

            itemsIndexed(
                items = episode.bodyParagraphs,
                key = { index, _ -> "body_$index" },
            ) { _, line ->
                Text(
                    text = line.ifEmpty { " " },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        lineHeight = 28.sp,
                    ),
                )
            }

            if (episode.afterwordParagraphs.isNotEmpty()) {
                item(key = "afterword_divider") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
                itemsIndexed(
                    items = episode.afterwordParagraphs,
                    key = { index, _ -> "afterword_$index" },
                ) { _, line ->
                    Text(
                        text = line.ifEmpty { " " },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        // ドラッグ可能なスクロールバー
        LazyListScrollbar(
            listState = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(vertical = 8.dp, horizontal = 2.dp),
        )
    }
}

/**
 * LazyListの内容に追従するドラッグ可能な縦スクロールバー。
 * アイテム数が少なくスクロール不要な場合は非表示。
 */
@Composable
private fun LazyListScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val layoutInfo = listState.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleCount = layoutInfo.visibleItemsInfo.size

    // スクロールが不要な場合はスクロールバーを非表示にする
    if (totalItems <= 0 || visibleCount >= totalItems) return

    val thumbFraction = (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.05f, 1f)
    val scrollFraction = listState.firstVisibleItemIndex.toFloat() / (totalItems - visibleCount).toFloat().coerceAtLeast(1f)

    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant
    val scope = rememberCoroutineScope()

    var trackHeightPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .width(8.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat() }
            .drawWithContent {
                // トラック（背景）を描画
                drawRoundRect(
                    color = trackColor,
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
                // サム（つまみ）を描画
                val thumbHeight = (size.height * thumbFraction).coerceAtLeast(40.dp.toPx())
                val maxTop = size.height - thumbHeight
                val thumbTop = (maxTop * scrollFraction).coerceIn(0f, maxTop)
                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(0f, thumbTop),
                    size = Size(size.width, thumbHeight),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
            .pointerInput(totalItems) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (trackHeightPx <= 0f) return@detectVerticalDragGestures
                    val thumbHeight = (trackHeightPx * thumbFraction).coerceAtLeast(40f)
                    val scrollableTrack = trackHeightPx - thumbHeight
                    if (scrollableTrack <= 0f) return@detectVerticalDragGestures
                    val newFraction = (scrollFraction + dragAmount / scrollableTrack).coerceIn(0f, 1f)
                    val targetIndex = (newFraction * (totalItems - visibleCount))
                        .toInt()
                        .coerceIn(0, totalItems - 1)
                    scope.launch {
                        listState.scrollToItem(targetIndex)
                    }
                }
            },
    )
}
