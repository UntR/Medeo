package com.untr.medeo.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.untr.medeo.R
import com.untr.medeo.data.local.WatchProgress
import com.untr.medeo.data.model.PlaySource
import com.untr.medeo.data.model.VodDetail
import com.untr.medeo.data.model.episodeSummary
import com.untr.medeo.data.model.matchingEpisodeIndex
import com.untr.medeo.ui.adaptive.AdaptiveWidthBox
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.adaptive.rememberMedeoWindowClass
import com.untr.medeo.ui.components.EpisodePicker
import com.untr.medeo.ui.components.InstantTabItem
import com.untr.medeo.ui.components.InstantTabRow
import com.untr.medeo.ui.components.LoadingState
import com.untr.medeo.ui.components.MedeoButton as Button
import com.untr.medeo.ui.components.MedeoTextButton as TextButton
import com.untr.medeo.ui.components.MessageState
import com.untr.medeo.ui.components.rememberMedeoImageRequest
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface

@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (sourceId: String, vodId: Long, playSourceIndex: Int, episodeIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    windowClass: MedeoWindowClass = rememberMedeoWindowClass(),
    viewModel: DetailViewModel = hiltViewModel()
) {
    val state = viewModel.uiState

    when {
        state.loading -> LoadingState("正在加载详情", modifier)
        state.error != null -> MessageState(
            message = state.error,
            modifier = modifier,
            actionLabel = if (state.requiresSourceSetup) "前往设置" else "重试",
            onAction = if (state.requiresSourceSetup) onOpenSettings else viewModel::load
        )
        state.details.isNotEmpty() -> DetailContent(
            details = state.details,
            favoriteKeys = state.favoriteKeys,
            progressByKey = state.progressByKey,
            onBack = onBack,
            onPlay = onPlay,
            onToggleFavorite = viewModel::toggleFavorite,
            windowClass = windowClass,
            modifier = modifier
        )
    }
}

@Composable
internal fun DetailContent(
    details: List<VodDetail>,
    favoriteKeys: Set<String>,
    progressByKey: Map<String, WatchProgress>,
    onBack: () -> Unit,
    onPlay: (sourceId: String, vodId: Long, playSourceIndex: Int, episodeIndex: Int) -> Unit,
    onToggleFavorite: (VodDetail) -> Unit,
    windowClass: MedeoWindowClass,
    modifier: Modifier = Modifier
) {
    var selectedDetailIndex by remember(details) { mutableIntStateOf(0) }
    val selectedDetail = details.getOrNull(selectedDetailIndex)
    val storedProgress = selectedDetail?.let { progressByKey[it.item.contentKey] ?: progressByKey[it.item.key] }
    var selectedLineIndex by remember(selectedDetailIndex, storedProgress?.playSourceName) {
        mutableIntStateOf(selectedDetail?.playSources?.indexOfFirst { it.name == storedProgress?.playSourceName }?.takeIf { it >= 0 } ?: 0)
    }
    val detail = details.getOrNull(selectedDetailIndex) ?: return
    val playSource = detail.playSources.getOrNull(selectedLineIndex)

    if (windowClass == MedeoWindowClass.Expanded) {
        TabletDetailContent(
            details = details,
            detail = detail,
            playSource = playSource,
            selectedDetailIndex = selectedDetailIndex,
            selectedLineIndex = selectedLineIndex,
            favorite = detail.item.contentKey in favoriteKeys || detail.item.key in favoriteKeys,
            progress = progressByKey[detail.item.contentKey] ?: progressByKey[detail.item.key],
            onSelectDetail = {
                selectedDetailIndex = it
                selectedLineIndex = 0
            },
            onSelectLine = { selectedLineIndex = it },
            onBack = onBack,
            onPlay = onPlay,
            onToggleFavorite = { onToggleFavorite(detail) },
            windowClass = windowClass,
            modifier = modifier
        )
    } else {
        PhoneDetailContent(
            details = details,
            detail = detail,
            playSource = playSource,
            selectedDetailIndex = selectedDetailIndex,
            selectedLineIndex = selectedLineIndex,
            favorite = detail.item.contentKey in favoriteKeys || detail.item.key in favoriteKeys,
            progress = progressByKey[detail.item.contentKey] ?: progressByKey[detail.item.key],
            onSelectDetail = {
                selectedDetailIndex = it
                selectedLineIndex = 0
            },
            onSelectLine = { selectedLineIndex = it },
            onBack = onBack,
            onPlay = onPlay,
            onToggleFavorite = { onToggleFavorite(detail) },
            windowClass = windowClass,
            modifier = modifier
        )
    }
}

@Composable
private fun PhoneDetailContent(
    details: List<VodDetail>,
    detail: VodDetail,
    playSource: PlaySource?,
    selectedDetailIndex: Int,
    selectedLineIndex: Int,
    favorite: Boolean,
    progress: WatchProgress?,
    onSelectDetail: (Int) -> Unit,
    onSelectLine: (Int) -> Unit,
    onBack: () -> Unit,
    onPlay: (sourceId: String, vodId: Long, playSourceIndex: Int, episodeIndex: Int) -> Unit,
    onToggleFavorite: () -> Unit,
    windowClass: MedeoWindowClass,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AdaptiveWidthBox(
            windowClass = windowClass,
            modifier = Modifier.fillMaxSize()
        ) {
            PhoneDetailList(
                details = details,
                detail = detail,
                playSource = playSource,
                selectedDetailIndex = selectedDetailIndex,
                selectedLineIndex = selectedLineIndex,
                favorite = favorite,
                progress = progress,
                onSelectDetail = onSelectDetail,
                onSelectLine = onSelectLine,
                onBack = onBack,
                onPlay = onPlay,
                onToggleFavorite = onToggleFavorite,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PhoneDetailList(
    details: List<VodDetail>,
    detail: VodDetail,
    playSource: PlaySource?,
    selectedDetailIndex: Int,
    selectedLineIndex: Int,
    favorite: Boolean,
    progress: WatchProgress?,
    onSelectDetail: (Int) -> Unit,
    onSelectLine: (Int) -> Unit,
    onBack: () -> Unit,
    onPlay: (sourceId: String, vodId: Long, playSourceIndex: Int, episodeIndex: Int) -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DetailToolbar(
                favorite = favorite,
                onBack = onBack,
                onToggleFavorite = onToggleFavorite
            )
        }

        item { DetailHeader(detail) }
        item { ContinueWatchingButton(detail, selectedLineIndex, progress, onPlay) }

        detail.playbackIssue?.let { issue ->
            item {
                IssueCard(issue)
            }
        }

        if (detail.playSources.isNotEmpty()) {
            if (details.size > 1) {
                item {
                    SourceTabs(
                        details = details,
                        selectedIndex = selectedDetailIndex,
                        selectedLineIndex = selectedLineIndex,
                        onSelected = onSelectDetail
                    )
                }
            }

            if (detail.playSources.size > 1) {
                item {
                    LineTabs(
                        playSources = detail.playSources,
                        selectedIndex = selectedLineIndex,
                        onSelected = onSelectLine
                    )
                }
            }

            playSource?.let { source ->
                item {
                    EpisodeHeading(detail.episodeSummary(selectedLineIndex))
                    EpisodePicker(
                        episodes = source.episodes,
                        selectedIndex = progress?.let { matchingEpisodeIndex(source.episodes, it.episodeName) },
                        onSelectEpisode = { onPlay(detail.item.sourceId, detail.item.vodId, selectedLineIndex, it) },
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)
                    )
                }
            }
        } else {
            item {
                Text("暂无可播放线路")
            }
        }
        item { SummaryCard(detail.content.orEmpty().ifBlank { "暂无简介" }) }

    }
}

@Composable
private fun TabletDetailContent(
    details: List<VodDetail>,
    detail: VodDetail,
    playSource: PlaySource?,
    selectedDetailIndex: Int,
    selectedLineIndex: Int,
    favorite: Boolean,
    progress: WatchProgress?,
    onSelectDetail: (Int) -> Unit,
    onSelectLine: (Int) -> Unit,
    onBack: () -> Unit,
    onPlay: (sourceId: String, vodId: Long, playSourceIndex: Int, episodeIndex: Int) -> Unit,
    onToggleFavorite: () -> Unit,
    windowClass: MedeoWindowClass,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AdaptiveWidthBox(
            windowClass = windowClass,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = 430.dp)
                        .weight(0.42f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        DetailToolbar(
                            favorite = favorite,
                            onBack = onBack,
                            onToggleFavorite = onToggleFavorite
                        )
                    }
                    item { ContinueWatchingButton(detail, selectedLineIndex, progress, onPlay) }
                    item { DetailHeader(detail) }
                    detail.playbackIssue?.let { issue ->
                        item {
                            IssueCard(issue)
                        }
                    }
                    item {
                        SummaryCard(detail.content.orEmpty().ifBlank { "暂无简介" })
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.58f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (detail.playSources.isNotEmpty()) {
                        if (details.size > 1) {
                            item {
                                SourceTabs(
                                    details = details,
                                    selectedIndex = selectedDetailIndex,
                                    selectedLineIndex = selectedLineIndex,
                                    onSelected = onSelectDetail
                                )
                            }
                        }

                        if (detail.playSources.size > 1) {
                            item {
                                LineTabs(
                                    playSources = detail.playSources,
                                    selectedIndex = selectedLineIndex,
                                    onSelected = onSelectLine
                                )
                            }
                        }

                        playSource?.let { source ->
                            item {
                                EpisodeHeading(detail.episodeSummary(selectedLineIndex))
                                EpisodePicker(
                                    episodes = source.episodes,
                                    selectedIndex = progress?.let { matchingEpisodeIndex(source.episodes, it.episodeName) },
                                    onSelectEpisode = { onPlay(detail.item.sourceId, detail.item.vodId, selectedLineIndex, it) },
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)
                                )
                            }
                        }
                    } else {
                        item {
                            Text("暂无可播放线路")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailToolbar(
    favorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = "详情",
            modifier = Modifier.weight(1f).padding(start = 6.dp),
            style = MaterialTheme.typography.titleLarge
        )
        Surface(
            shape = CircleShape,
            color = if (favorite) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            shadowElevation = 0.dp
        ) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    painter = painterResource(
                        if (favorite) R.drawable.ic_nav_favorite else R.drawable.ic_favorite_border
                    ),
                    contentDescription = if (favorite) "取消收藏" else "收藏",
                    tint = if (favorite) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingButton(
    detail: VodDetail,
    selectedLineIndex: Int,
    progress: WatchProgress?,
    onPlay: (sourceId: String, vodId: Long, playSourceIndex: Int, episodeIndex: Int) -> Unit
) {
    val action = detailPlaybackAction(detail, selectedLineIndex, progress)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = { action.episodeIndex?.let { onPlay(detail.item.sourceId, detail.item.vodId, selectedLineIndex, it) } },
            enabled = action.episodeIndex != null,
            modifier = Modifier.fillMaxWidth()
        ) { Text(action.label) }
        action.status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeader(detail: VodDetail) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .width(106.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = rememberMedeoImageRequest(detail.item.pic),
                    contentDescription = detail.item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.item.name,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOfNotNull(detail.item.year, detail.item.area, detail.item.typeName)
                        .take(3)
                        .forEach { value -> MetaPill(value) }
                }
                Text(
                    text = detail.item.sourceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp)
                )
                DetailLine("导演", detail.director)
                DetailLine("主演", detail.actor)
            }
        }
    }
}

@Composable
private fun MetaPill(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
internal fun SummaryCard(text: String) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = "简介",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起简介" else "展开简介") }
        }
    }
}

@Composable
private fun IssueCard(issue: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
        contentColor = MaterialTheme.colorScheme.error,
        shape = RoundedCornerShape(18.dp)
    ) {
        Text(
            text = "当前源预检提示：$issue",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String?) {
    if (!value.isNullOrBlank()) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun EpisodeHeading(summary: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("选集", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Text(summary, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceTabs(
    details: List<VodDetail>,
    selectedIndex: Int,
    selectedLineIndex: Int,
    onSelected: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "播放来源",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        InstantTabRow(
            items = details.mapIndexed { index, detail ->
                val summary = detail.episodeSummary(if (index == selectedIndex) selectedLineIndex else null)
                val issueMark = if (detail.playbackIssue == null) "" else " !"
                InstantTabItem(
                    id = "${detail.item.sourceId}-${detail.item.vodId}-$index",
                    label = "${detail.item.sourceName}${issueMark} · $summary"
                )
            },
            selectedIndex = selectedIndex,
            onSelected = onSelected,
            contentPadding = PaddingValues(horizontal = 2.dp)
        )
    }
}

@Composable
private fun LineTabs(
    playSources: List<PlaySource>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "线路",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        InstantTabRow(
            items = playSources.mapIndexed { index, source ->
                InstantTabItem(
                    id = "line-$index-${source.name}",
                    label = source.name
                )
            },
            selectedIndex = selectedIndex,
            onSelected = onSelected,
            contentPadding = PaddingValues(horizontal = 2.dp)
        )
    }
}
