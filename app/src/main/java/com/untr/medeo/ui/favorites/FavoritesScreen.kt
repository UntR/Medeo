package com.untr.medeo.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.untr.medeo.R
import com.untr.medeo.data.model.VodItem
import com.untr.medeo.ui.adaptive.AdaptiveWidthBox
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.adaptive.rememberMedeoWindowClass
import com.untr.medeo.ui.components.MedeoDialog
import com.untr.medeo.ui.components.MedeoSearchField
import com.untr.medeo.ui.components.MedeoSegments
import com.untr.medeo.ui.components.MedeoTextButton as TextButton
import com.untr.medeo.ui.components.PosterCard
import com.untr.medeo.ui.components.WatchCard
import kotlinx.coroutines.flow.collectLatest
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold

@Composable
fun FavoritesScreen(
    onOpenDetail: (VodItem) -> Unit,
    onContinueRecent: (VodItem) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    windowClass: MedeoWindowClass = rememberMedeoWindowClass(),
    initiallyShowHistory: Boolean = false,
    onBack: (() -> Unit)? = null,
    viewModel: FavoritesViewModel = hiltViewModel()
) {
    val state = viewModel.uiState
    val columns = when {
        LocalDensity.current.fontScale > 1.25f || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360 -> 2
        windowClass.usesWideLayout -> 4
        else -> 3
    }
    var showHistory by rememberSaveable { mutableStateOf(initiallyShowHistory) }
    var query by rememberSaveable { mutableStateOf("") }
    var clearConfirmationVisible by rememberSaveable { mutableStateOf(false) }
    val snackbarHost = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.navigationEvents.collect { event ->
            when (event) {
                is FavoritesNavigationEvent.OpenDetail -> onOpenDetail(event.item)
                is FavoritesNavigationEvent.ContinueRecent -> onContinueRecent(event.item)
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.deletedEvents.collectLatest { item ->
            snackbarHost.currentSnackbarData?.dismiss()
            if (snackbarHost.showSnackbar(
                    message = "已删除 ${item.item.name} 的观看记录",
                    actionLabel = "撤销",
                    withDismissAction = true
                ) == SnackbarResult.ActionPerformed
            ) viewModel.undoDelete(item)
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHost) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { padding ->
        AdaptiveWidthBox(windowClass = windowClass, modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "返回")
                        }
                    }
                    Text("收藏", style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
                }
                MedeoSegments(listOf("我的收藏", "观看记录"), if (showHistory) 1 else 0) {
                    showHistory = it == 1
                }
                if (state.loading || state.resolvingContentKey != null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (showHistory) {
                    MedeoSearchField(query, { query = it }, "搜索观看记录中的片名",
                        Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    state.recoveryMessage?.let { message ->
                        item {
                            Column {
                                Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (state.requiresSourceSetup) {
                                    TextButton(onClick = onOpenSettings) { Text("前往设置") }
                                } else if (state.failedFavorite != null) {
                                    TextButton(onClick = viewModel::deleteFailedFavorite) { Text("删除收藏") }
                                }
                                Text("可再次点击条目重试", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (showHistory) {
                        val visibleItems = filterWatchHistory(state.recentItems, query)
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${state.recentItems.size} 条观看记录", modifier = Modifier.weight(1f))
                                if (state.recentItems.isNotEmpty()) {
                                    TextButton(onClick = { clearConfirmationVisible = true }) { Text("清空全部", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                        if (!state.loading && visibleItems.isEmpty()) {
                            item { Text(if (query.isBlank()) "暂无观看记录" else "没有匹配的观看记录") }
                        }
                        items(visibleItems, key = { it.contentKey }) { item ->
                            RecentWatchRow(item, viewModel::openRecentDetail, viewModel::continueRecent, viewModel::deleteRecent)
                        }
                    } else {
                        state.recentItems.firstOrNull()?.let { recent ->
                            item {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("最近观看", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    TextButton(onClick = { showHistory = true }) { Text("全部记录") }
                                }
                                WatchCard(recent.progress, { viewModel.openRecentDetail(recent) },
                                    { viewModel.continueRecent(recent) }, loading = state.resolvingContentKey != null)
                            }
                        }
                        if (!state.loading && state.items.isEmpty()) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(vertical = 50.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(painterResource(R.drawable.ic_favorite_border), null, Modifier.size(42.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("暂无收藏，可在详情页加入收藏", Modifier.padding(top = 12.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (state.items.isNotEmpty()) {
                            item { Text("我的收藏 · ${state.items.size}", style = MaterialTheme.typography.titleMedium) }
                        }
                        items(state.items.chunked(columns), key = { it.first().key }) { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                row.forEach { item ->
                                    PosterCard(item.name, item.pic, Modifier.weight(1f)) { viewModel.openFavorite(item) }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (clearConfirmationVisible) {
        MedeoDialog(
            onDismissRequest = { clearConfirmationVisible = false },
            title = { Text("清空全部观看记录？") },
            text = { Text("这只会删除本机的全部观看进度（包含搜索未显示的记录），不会删除收藏或缓存。") },
            confirmButton = {
                TextButton(onClick = { clearConfirmationVisible = false; viewModel.clearRecent() }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { clearConfirmationVisible = false }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecentWatchRow(
    item: RecentWatchItem,
    onClick: (RecentWatchItem) -> Unit,
    onContinue: (RecentWatchItem) -> Unit,
    onDelete: (RecentWatchItem) -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDelete(item)
            false
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().clearAndSetSemantics {}.clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.errorContainer).padding(22.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
                    Text("删除记录")
                }
            }
        }
    ) {
        WatchCard(item.progress, { onClick(item) }, { onContinue(item) }, onDelete = { onDelete(item) })
    }
}
