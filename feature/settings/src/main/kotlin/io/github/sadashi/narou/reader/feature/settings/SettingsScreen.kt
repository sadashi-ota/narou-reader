package io.github.sadashi.narou.reader.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sadashi.narou.reader.core.model.ReadingMode
import io.github.sadashi.narou.reader.core.ui.components.NarouTopAppBar
import io.github.sadashi.narou.reader.core.ui.components.WifiConfirmDialog

@Composable
fun SettingsRoute(
    appVersion: String,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        appVersion = appVersion,
        onReadingModeSelected = viewModel::onReadingModeSelected,
        onOfflineModeChanged = viewModel::onOfflineModeChanged,
        onRefreshClicked = viewModel::onRefreshClicked,
        onConfirmNonWifiRefresh = viewModel::onConfirmNonWifiRefresh,
        onDismissWifiDialog = viewModel::onDismissWifiDialog,
        onStatusMessageShown = viewModel::clearStatusMessage,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    appVersion: String,
    onReadingModeSelected: (ReadingMode) -> Unit,
    onOfflineModeChanged: (Boolean) -> Unit,
    onRefreshClicked: () -> Unit,
    onConfirmNonWifiRefresh: () -> Unit,
    onDismissWifiDialog: () -> Unit,
    onStatusMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onStatusMessageShown()
    }

    if (uiState.showWifiConfirmDialog) {
        WifiConfirmDialog(
            onConfirm = onConfirmNonWifiRefresh,
            onDismiss = onDismissWifiDialog,
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            NarouTopAppBar(title = { Text("設定") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding),
        ) {
            Text(
                text = "表示モード",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            ReadingMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onReadingModeSelected(mode) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(
                        selected = uiState.readingMode == mode,
                        onClick = { onReadingModeSelected(mode) },
                    )
                    Column {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = if (mode == ReadingMode.HORIZONTAL) {
                                "横書き・縦方向スクロール（デフォルト）"
                            } else {
                                "日本語縦書き・右から左へページ送り"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ListItem(
                headlineContent = { Text("オフラインモード") },
                supportingContent = {
                    Text("ONの時は通信を一切行いません")
                },
                trailingContent = {
                    Switch(
                        checked = uiState.isOfflineMode,
                        onCheckedChange = onOfflineModeChanged,
                    )
                },
                modifier = Modifier.clickable {
                    onOfflineModeChanged(!uiState.isOfflineMode)
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ListItem(
                headlineContent = { Text("ダウンロード情報更新") },
                supportingContent = {
                    val progress = uiState.refreshProgress
                    if (uiState.isOfflineMode) {
                        Text("オフラインモードがONのため更新できません")
                    } else if (uiState.isRefreshing && progress != null && progress.totalNovels > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "更新チェック中: ${progress.completedNovels} / ${progress.totalNovels} " +
                                    "(${progress.currentNovelTitle})",
                            )
                            LinearProgressIndicator(
                                progress = {
                                    progress.completedNovels.toFloat() / progress.totalNovels.toFloat()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else if (uiState.isRefreshing) {
                        Text("ダウンロード済み作品を確認しています...")
                    } else {
                        Text("タップしてダウンロード済み小説の最新状態を確認・更新します")
                    }
                },
                modifier = Modifier.clickable(enabled = !uiState.isRefreshing && !uiState.isOfflineMode) {
                    onRefreshClicked()
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ListItem(
                headlineContent = { Text("バージョン") },
                supportingContent = { Text(appVersion) },
            )
        }
    }
}
