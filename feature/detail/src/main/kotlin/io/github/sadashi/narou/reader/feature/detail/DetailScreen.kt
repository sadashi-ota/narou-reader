package io.github.sadashi.narou.reader.feature.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.ReadingBookmark
import io.github.sadashi.narou.reader.core.ui.components.ErrorMessageView
import io.github.sadashi.narou.reader.core.ui.components.LazyListVerticalScrollbar
import io.github.sadashi.narou.reader.core.ui.components.LoadingView
import io.github.sadashi.narou.reader.core.ui.components.NarouTopAppBar
import io.github.sadashi.narou.reader.core.ui.components.WifiConfirmDialog

@Composable
fun DetailRoute(
    onBackClick: () -> Unit,
    onEpisodeClick: (ncode: String, episodeNumber: Int, totalEpisodes: Int, novelType: NovelType) -> Unit,
    onContinueReadingClick: (ncode: String, episodeNumber: Int, totalEpisodes: Int, novelType: NovelType) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DetailScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onRetry = viewModel::loadDetail,
        onBookmarkClick = viewModel::onBookmarkClick,
        onConfirmUnbookmark = viewModel::onConfirmUnbookmark,
        onDismissUnbookmarkDialog = viewModel::onDismissUnbookmarkDialog,
        onDownloadClick = viewModel::onDownloadButtonClick,
        onDownloadAll = viewModel::onDownloadAllSelected,
        onDownloadRange = viewModel::onDownloadRangeSelected,
        onDismissDownloadRangeDialog = viewModel::onDismissDownloadRangeDialog,
        onConfirmNonWifiDownload = viewModel::onConfirmNonWifiDownload,
        onDismissWifiDialog = viewModel::onDismissWifiDialog,
        onDeleteClick = viewModel::onDeleteButtonClick,
        onDeleteAll = viewModel::onDeleteAllEpisodes,
        onDeleteSelected = viewModel::onDeleteSelectedEpisodes,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
        onEpisodeClick = onEpisodeClick,
        onContinueReadingClick = onContinueReadingClick,
        onStatusMessageShown = viewModel::clearStatusMessage,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    uiState: DetailUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onBookmarkClick: () -> Unit,
    onConfirmUnbookmark: () -> Unit,
    onDismissUnbookmarkDialog: () -> Unit,
    onDownloadClick: () -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadRange: (Int, Int) -> Unit,
    onDismissDownloadRangeDialog: () -> Unit,
    onConfirmNonWifiDownload: () -> Unit,
    onDismissWifiDialog: () -> Unit,
    onDeleteClick: () -> Unit,
    onDeleteAll: () -> Unit,
    onDeleteSelected: (List<Int>) -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onEpisodeClick: (ncode: String, episodeNumber: Int, totalEpisodes: Int, novelType: NovelType) -> Unit,
    onContinueReadingClick: (ncode: String, episodeNumber: Int, totalEpisodes: Int, novelType: NovelType) -> Unit,
    onStatusMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackBarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackBarHostState.showSnackbar(msg)
        onStatusMessageShown()
    }

    if (uiState.showUnbookmarkConfirmDialog) {
        AlertDialog(
            onDismissRequest = onDismissUnbookmarkDialog,
            title = { Text("ブックマーク解除の確認") },
            text = {
                Text("ブックマークを解除すると、ダウンロード済みのエピソードも削除されます。よろしいですか？")
            },
            confirmButton = {
                Button(onClick = onConfirmUnbookmark) {
                    Text("解除して削除")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUnbookmarkDialog) {
                    Text("キャンセル")
                }
            },
        )
    }

    val detail = uiState.novelDetail
    if (uiState.showDownloadRangeDialog && detail != null) {
        DownloadRangeDialog(
            totalEpisodes = detail.episodes.size.coerceAtLeast(1),
            onDownloadAll = onDownloadAll,
            onDownloadRange = onDownloadRange,
            onDismiss = onDismissDownloadRangeDialog,
        )
    }

    if (uiState.showWifiConfirmDialog) {
        WifiConfirmDialog(
            onConfirm = onConfirmNonWifiDownload,
            onDismiss = onDismissWifiDialog,
        )
    }

    if (uiState.showDeleteDialog && detail != null) {
        DeleteDownloadedDialog(
            downloadedEpisodes = detail.episodes.filter { it.isDownloaded },
            onDeleteAll = onDeleteAll,
            onDeleteSelected = onDeleteSelected,
            onDismiss = onDismissDeleteDialog,
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            NarouTopAppBar(
                title = {
                    Text(
                        text = detail?.title ?: "作品詳細",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackBarHostState) },
    ) { innerPadding ->
        when {
            uiState.isLoading && detail == null -> {
                LoadingView(modifier = Modifier.padding(innerPadding))
            }
            uiState.errorMessage != null && detail == null -> {
                ErrorMessageView(
                    message = uiState.errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.padding(innerPadding),
                )
            }
            detail != null -> {
                val chapterSections = remember(detail.episodes) {
                    groupEpisodesByChapter(detail.episodes)
                }
                val listState = rememberLazyListState()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "detail_header") {
                            NovelDetailHeader(
                                detail = detail,
                                readingBookmark = if (detail.isBookmarked) uiState.readingBookmark else null,
                                isDownloading = uiState.isDownloading,
                                isOfflineMode = uiState.isOfflineMode,
                                downloadProgressText = uiState.downloadProgress?.let {
                                    "ダウンロード中: ${it.completedCount} / ${it.totalCount}"
                                },
                                downloadProgressFraction = uiState.downloadProgress?.let {
                                    if (it.totalCount > 0) it.completedCount.toFloat() / it.totalCount else 0f
                                },
                                onBookmarkClick = onBookmarkClick,
                                onDownloadClick = onDownloadClick,
                                onDeleteClick = onDeleteClick,
                                onContinueReadingClick = { episodeNumber ->
                                    onContinueReadingClick(
                                        detail.ncode,
                                        episodeNumber,
                                        detail.episodes.size.coerceAtLeast(detail.episodeCount),
                                        detail.novelType,
                                    )
                                },
                            )
                        }

                        item(key = "episode_list_title") {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                            Text(
                                text = "エピソード一覧 (${detail.episodes.size}話)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        chapterSections.forEachIndexed { sectionIndex, section ->
                            if (!section.chapterTitle.isNullOrBlank()) {
                                stickyHeader(
                                    key = "chapter_${sectionIndex}_${section.chapterTitle}",
                                    contentType = "chapter_header",
                                ) {
                                    ChapterStickyHeader(title = section.chapterTitle)
                                }
                            }

                            items(
                                items = section.episodes,
                                key = { it.episodeNumber },
                                contentType = { "episode_item" },
                            ) { episode ->
                                val isReadingBookmarked = detail.isBookmarked &&
                                    uiState.readingBookmark?.episodeNumber == episode.episodeNumber
                                EpisodeListItem(
                                    episode = episode,
                                    isReadingBookmarked = isReadingBookmarked,
                                    onClick = {
                                        onEpisodeClick(
                                            detail.ncode,
                                            episode.episodeNumber,
                                            detail.episodes.size.coerceAtLeast(detail.episodeCount),
                                            detail.novelType,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    LazyListVerticalScrollbar(
                        listState = listState,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
    }
}

private const val SYNOPSIS_COLLAPSED_MAX_LINES = 3

@Composable
private fun NovelDetailHeader(
    detail: NovelDetail,
    readingBookmark: ReadingBookmark?,
    isDownloading: Boolean,
    isOfflineMode: Boolean,
    downloadProgressText: String?,
    downloadProgressFraction: Float?,
    onBookmarkClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onContinueReadingClick: (Int) -> Unit,
) {
    val hasDownloaded = detail.episodes.any { it.isDownloaded }
    val compactButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = detail.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "作者: ${detail.author}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            NovelMetadataTag(text = detail.genre)
            NovelMetadataTag(text = if (detail.isCompleted) "完結済" else "連載中")
            NovelMetadataTag(text = "全${detail.episodeCount}話")
        }

        if (detail.lastUpdatedAt.isNotBlank()) {
            Text(
                text = "最終更新日: ${detail.lastUpdatedAt}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (detail.isBookmarked) {
                Button(
                    onClick = onBookmarkClick,
                    contentPadding = compactButtonPadding,
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("ブックマーク済み")
                }
            } else {
                OutlinedButton(
                    onClick = onBookmarkClick,
                    contentPadding = compactButtonPadding,
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("ブックマーク")
                }
            }

            Button(
                onClick = onDownloadClick,
                enabled = detail.isBookmarked && !isDownloading && !isOfflineMode,
                contentPadding = compactButtonPadding,
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("ダウンロード")
            }

            if (hasDownloaded) {
                OutlinedButton(
                    onClick = onDeleteClick,
                    enabled = !isDownloading,
                    contentPadding = compactButtonPadding,
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("ダウンロード削除")
                }
            }
        }

        if (readingBookmark != null) {
            Button(
                onClick = { onContinueReadingClick(readingBookmark.episodeNumber) },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Bookmarks,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("続きから読む（第${readingBookmark.episodeNumber}話）")
            }
        }

        if (isDownloading && downloadProgressText != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = downloadProgressText,
                    style = MaterialTheme.typography.bodySmall,
                )
                LinearProgressIndicator(
                    progress = { downloadProgressFraction ?: 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (detail.synopsis.isNotBlank()) {
            ExpandableSynopsisCard(
                ncode = detail.ncode,
                synopsis = detail.synopsis,
            )
        }
    }
}

@Composable
private fun NovelMetadataTag(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ExpandableSynopsisCard(
    ncode: String,
    synopsis: String,
    modifier: Modifier = Modifier,
) {
    var isExpanded by remember(ncode) { mutableStateOf(false) }
    var hasOverflow by remember(ncode, synopsis) { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = "あらすじ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = synopsis,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (isExpanded) Int.MAX_VALUE else SYNOPSIS_COLLAPSED_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (!isExpanded) {
                        hasOverflow = result.hasVisualOverflow
                    }
                },
            )
            if (hasOverflow || isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = if (isExpanded) "閉じる" else "もっと見る",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { isExpanded = !isExpanded }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

internal data class EpisodeChapterSection(
    val chapterTitle: String?,
    val episodes: List<EpisodeSummary>,
)

internal fun groupEpisodesByChapter(
    episodes: List<EpisodeSummary>,
): List<EpisodeChapterSection> {
    if (episodes.isEmpty()) return emptyList()
    val sections = mutableListOf<EpisodeChapterSection>()
    var currentTitle = episodes.first().chapterTitle?.trim()?.takeIf { it.isNotEmpty() }
    var currentGroup = mutableListOf<EpisodeSummary>()

    for (episode in episodes) {
        val normalizedTitle = episode.chapterTitle?.trim()?.takeIf { it.isNotEmpty() }
        if (currentGroup.isNotEmpty() && normalizedTitle != currentTitle) {
            sections += EpisodeChapterSection(currentTitle, currentGroup)
            currentTitle = normalizedTitle
            currentGroup = mutableListOf()
        }
        currentGroup += episode
    }
    if (currentGroup.isNotEmpty()) {
        sections += EpisodeChapterSection(currentTitle, currentGroup)
    }
    return sections
}

@Composable
private fun ChapterStickyHeader(title: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun EpisodeListItem(
    episode: EpisodeSummary,
    isReadingBookmarked: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isReadingBookmarked) {
                        Icon(
                            imageVector = Icons.Default.Bookmarks,
                            contentDescription = "しおり",
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    if (episode.hasUpdate) {
                        SuggestionChip(
                            onClick = onClick,
                            label = { Text("更新あり") },
                        )
                    }
                    if (episode.isDownloaded) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "ダウンロード済み",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (episode.lastUpdatedAt.isNotBlank()) {
                Text(
                    text = "最終更新日: ${episode.lastUpdatedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DownloadRangeDialog(
    totalEpisodes: Int,
    onDownloadAll: () -> Unit,
    onDownloadRange: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var downloadAll by remember { mutableStateOf(true) }
    var startInput by remember { mutableStateOf("1") }
    var endInput by remember { mutableStateOf(totalEpisodes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("エピソードのダウンロード") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { downloadAll = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = downloadAll, onClick = { downloadAll = true })
                    Text("全話 (1〜$totalEpisodes 話)")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { downloadAll = false },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = !downloadAll, onClick = { downloadAll = false })
                    Text("範囲選択")
                }
                if (!downloadAll) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = startInput,
                            onValueChange = { startInput = it.filter(Char::isDigit) },
                            label = { Text("開始話") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Text("〜")
                        OutlinedTextField(
                            value = endInput,
                            onValueChange = { endInput = it.filter(Char::isDigit) },
                            label = { Text("終了話") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (downloadAll) {
                        onDownloadAll()
                    } else {
                        val s = startInput.toIntOrNull()?.coerceIn(1, totalEpisodes) ?: 1
                        val e = endInput.toIntOrNull()?.coerceIn(1, totalEpisodes) ?: totalEpisodes
                        onDownloadRange(s, e)
                    }
                },
            ) {
                Text("ダウンロード開始")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        },
    )
}

@Composable
private fun DeleteDownloadedDialog(
    downloadedEpisodes: List<EpisodeSummary>,
    onDeleteAll: () -> Unit,
    onDeleteSelected: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedNumbers = remember { mutableStateListOf<Int>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ダウンロード済みエピソードの削除") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDeleteAll,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("全話削除 (${downloadedEpisodes.size}話)")
                }
                HorizontalDivider()
                Text(
                    text = "個別に削除する話数を選択",
                    style = MaterialTheme.typography.labelMedium,
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    downloadedEpisodes.forEach { ep ->
                        val checked = ep.episodeNumber in selectedNumbers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) {
                                        selectedNumbers.remove(ep.episodeNumber)
                                    } else {
                                        selectedNumbers.add(ep.episodeNumber)
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        if (ep.episodeNumber !in selectedNumbers) {
                                            selectedNumbers.add(ep.episodeNumber)
                                        }
                                    } else {
                                        selectedNumbers.remove(ep.episodeNumber)
                                    }
                                },
                            )
                            Text(
                                text = "${ep.episodeNumber}. ${ep.title}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDeleteSelected(selectedNumbers.toList()) },
                enabled = selectedNumbers.isNotEmpty(),
            ) {
                Text("選択を削除")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        },
    )
}
