package com.untr.medeo.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.core.content.FileProvider
import com.untr.medeo.data.api.VodSource
import com.untr.medeo.data.diagnostics.DiagnosticLogStatus
import com.untr.medeo.data.local.AppSettings
import com.untr.medeo.data.local.AppThemeMode
import com.untr.medeo.data.local.SettingsStore
import com.untr.medeo.data.local.SourceHealthRecord
import com.untr.medeo.data.local.SourceHealthStatus
import com.untr.medeo.data.repo.CacheUsage
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.components.LoadingState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun SettingsOptionsScreen(
    category: SettingsCategory,
    windowClass: MedeoWindowClass,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state = viewModel.uiState
    val settings = state.settings
    val context = LocalContext.current
    SettingsPage(category.title, windowClass, onBack) {
        if (settings == null) {
            item { LoadingState("正在加载设置") }
            return@SettingsPage
        }
        when (category) {
            SettingsCategory.Appearance -> item {
                SettingSwitchRow(
                    title = "夜间模式",
                    checked = settings.themeMode == AppThemeMode.NIGHT,
                    onCheckedChange = { viewModel.setThemeMode(if (it) AppThemeMode.NIGHT else AppThemeMode.DAY) }
                )
            }
            SettingsCategory.Playback -> item {
                SettingSwitchRow("仅 Wi-Fi 自动播放",
                    settings.wifiOnlyPlay, viewModel::setWifiOnlyPlay)
            }
            SettingsCategory.Storage -> item {
                CacheCard(settings, state.cacheUsage, state.clearingCache, state.message,
                    viewModel::setMediaCacheMb, viewModel::setImageCacheMb, viewModel::clearCache)
            }
            SettingsCategory.Diagnostics -> item {
                DiagnosticLogCard(state.diagnosticLogStatus, state.diagnosticMessage,
                    viewModel::setDiagnosticLogging,
                    { viewModel.exportDiagnosticLog(context::shareDiagnosticLog) },
                    viewModel::clearDiagnosticLog)
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun RuleRepositoryScreen(
    windowClass: MedeoWindowClass,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state = viewModel.uiState
    SettingsPage("规则仓库", windowClass, onBack) {
        item {
            val settings = state.settings
            if (settings == null) LoadingState("正在加载规则")
            else RuleRepositorySettings(state, settings, viewModel)
        }
    }
    RuleUpdateDialogs(viewModel)
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun RuleUpdateDialogs(viewModel: SettingsViewModel) {
    val state = viewModel.uiState
    state.ruleUpdatePreview?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRuleUpdate,
            title = { Text("确认安装规则") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        val count = preview.legacyRules?.sources?.size ?: preview.entriesToInstall.size
                        Text("将安装 $count 条兼容规则。弃用和已移除的条目会退出远端规则集。")
                    }
                    if (preview.changes.isEmpty()) item { Text("目录未检测到变更") }
                    items(preview.changes) { Text(it) }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::applyRuleUpdate) { Text("下载并应用") } },
            dismissButton = { TextButton(onClick = viewModel::dismissRuleUpdate) { Text("取消") } }
        )
    }
    state.localRuleImport?.let { rule ->
        AlertDialog(
            onDismissRequest = viewModel::dismissLocalImport,
            title = { Text("导入规则") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${rule.name} · ${rule.version}")
                    Text("ID · ${rule.id}")
                    if (state.sources.any { it.id == rule.id }) {
                        Text("同 ID 的规则已存在，导入后优先使用这份本地规则。")
                    }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::confirmLocalImport) { Text("确认导入") } },
            dismissButton = { TextButton(onClick = viewModel::dismissLocalImport) { Text("取消") } }
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun RuleRepositorySettings(
    state: SettingsUiState,
    settings: AppSettings,
    viewModel: SettingsViewModel
) {
    SettingSectionCard {
        OutlinedTextField(
            value = state.sourceManifestUrlDraft,
            onValueChange = viewModel::setSourceManifestUrlDraft,
            enabled = !state.refreshingSources,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            singleLine = true,
            label = { Text("规则目录 URL") },
            placeholder = { Text("https://example.com/rules/index.json") }
        )
        val installed = settings.installedRules
        val summary = when {
            installed?.index != null -> "格式 v${installed.index.schemaVersion} · ${installed.sources.size} 条远端规则"
            installed != null -> "旧版清单 v${installed.legacyVersion} · ${installed.sources.size} 条远端规则"
            settings.remoteSourceManifestJson != null -> "已缓存旧版清单"
            else -> "仅使用内置规则"
        }
        val time = installed?.index?.updatedAt ?: settings.remoteSourceManifestUpdatedAt
        val updated = time?.let {
            " · " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(it))
        }.orEmpty()
        Text(
            text = summary + updated,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = viewModel::checkRuleUpdates,
                enabled = !state.refreshingSources && state.sourceManifestUrlDraft.isNotBlank()
            ) {
                Text(if (state.refreshingSources) "处理中" else "检查更新")
            }
            TextButton(onClick = viewModel::saveSourceManifestUrl, enabled = !state.refreshingSources) {
                Text("保存")
            }
            TextButton(
                onClick = viewModel::clearRemoteSources,
                enabled = !state.refreshingSources && (installed != null || settings.remoteSourceManifestJson != null)
            ) {
                Text("清除远端规则")
            }
        }
        state.ruleUpdateMessage?.let { message ->
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SourceRow(
    source: VodSource,
    checked: Boolean,
    health: SourceHealthRecord?,
    testing: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onTest: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp), RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = source.name,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
        val version = source.ruleVersion?.let { " · $it" }.orEmpty()
        val origin = when { source.isLocal -> "本地"; source.isRemote -> "远端"; else -> "内置" }
        val currentHealth = health?.takeIf { record ->
            record.baseUrl == source.baseUrl || (record.baseUrl == null && !source.isRemote && !source.isLocal)
        }
        val healthText = remember(currentHealth) { currentHealth?.displayText() }
        Text(
            text = "CMS$version · $origin",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (testing) "正在测试 API" else healthText ?: "尚未测试 API",
                style = MaterialTheme.typography.bodySmall,
                color = if (currentHealth?.status == SourceHealthStatus.UNAVAILABLE && !testing) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onTest,
                enabled = !testing
            ) {
                Text("测试 API")
            }
        }
    }
}

private fun SourceHealthRecord.displayText(): String {
    val statusText = when (status) {
        SourceHealthStatus.AVAILABLE -> "API 可用"
        SourceHealthStatus.UNAVAILABLE -> "API 不可用"
    }
    val checkedTime = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        .format(Date(checkedAt))
    return "$statusText · $checkedTime · ${durationMs} ms"
}

@Composable
private fun DiagnosticLogCard(
    status: DiagnosticLogStatus,
    message: String?,
    onEnabledChange: (Boolean) -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit
) {
    SettingSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            ) {
                Text(
                    text = "播放诊断日志",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (status.enabled) "已开启，仅本次运行" else "已关闭",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Switch(
                checked = status.enabled,
                onCheckedChange = onEnabledChange
            )
        }
        Text(
            text = "日志大小 ${status.sizeBytes.toReadableDiagnosticSize()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onExport, enabled = status.hasLog) {
                Text("导出")
            }
            TextButton(onClick = onClear, enabled = status.hasLog) {
                Text("清除")
            }
        }
        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
internal fun CacheCard(
    settings: AppSettings,
    usage: CacheUsage?,
    clearing: Boolean,
    message: String?,
    onMediaCacheMbChange: (Int) -> Unit,
    onImageCacheMbChange: (Int) -> Unit,
    onClear: () -> Unit
) {
    var showClearConfirmation by remember { mutableStateOf(false) }
    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text("清空全部缓存？") },
            text = {
                Text("将删除媒体、图片和接口缓存；不会删除收藏、观看进度或设置。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmation = false
                        onClear()
                    },
                    enabled = !clearing
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("取消")
                }
            }
        )
    }

    SettingSectionCard {
        Text(
            text = "缓存",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (usage == null) {
                "正在统计缓存占用"
            } else {
                "当前占用 ${usage.totalBytes.toReadableSize()}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 6.dp)
        )
        usage?.let {
            Text(
                text = "媒体 ${it.mediaBytes.toReadableSize()} / 图片 ${it.imageBytes.toReadableSize()} / HTTP ${it.httpBytes.toReadableSize()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Text(
            text = "上限：媒体 ${settings.mediaCacheMb} MB / 图片 ${settings.imageCacheMb} MB / HTTP ${settings.httpCacheMb} MB",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        CacheLimitSlider(
            title = "媒体缓存上限",
            valueMb = settings.mediaCacheMb,
            minMb = SettingsStore.MIN_MEDIA_CACHE_MB,
            maxMb = SettingsStore.MAX_MEDIA_CACHE_MB,
            stepMb = 100,
            onValueChange = onMediaCacheMbChange
        )
        CacheLimitSlider(
            title = "图片缓存上限",
            valueMb = settings.imageCacheMb,
            minMb = SettingsStore.MIN_IMAGE_CACHE_MB,
            maxMb = SettingsStore.MAX_IMAGE_CACHE_MB,
            stepMb = 50,
            onValueChange = onImageCacheMbChange
        )
        Text(
            text = "上限调整后重启应用生效",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
        Button(
            onClick = { showClearConfirmation = true },
            enabled = !clearing,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(if (clearing) "清空中" else "清空缓存")
        }
        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun CacheLimitSlider(
    title: String,
    valueMb: Int,
    minMb: Int,
    maxMb: Int,
    stepMb: Int,
    onValueChange: (Int) -> Unit
) {
    Column(
        modifier = Modifier.padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$valueMb MB",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = valueMb.toFloat(),
            onValueChange = { rawValue ->
                onValueChange(rawValue.roundToCacheStep(stepMb).coerceIn(minMb, maxMb))
            },
            valueRange = minMb.toFloat()..maxMb.toFloat(),
            steps = ((maxMb - minMb) / stepMb - 1).coerceAtLeast(0)
        )
    }
}

private fun Float.roundToCacheStep(stepMb: Int): Int =
    (this / stepMb).roundToInt() * stepMb

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, Modifier.weight(1f).padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

private fun Long.toReadableSize(): String {
    val mb = this / (1024.0 * 1024.0)
    return if (mb >= 10) {
        "${mb.roundToInt()} MB"
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

private fun Long.toReadableDiagnosticSize(): String {
    if (this <= 0L) return "0 KB"
    if (this < 1024L * 1024L) {
        return String.format(Locale.US, "%.1f KB", this / 1024.0)
    }
    return String.format(Locale.US, "%.1f MB", this / (1024.0 * 1024.0))
}

private fun Context.shareDiagnosticLog(file: File) {
    val uri = FileProvider.getUriForFile(
        this,
        "$packageName.fileprovider",
        file
    )
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(shareIntent, "导出诊断日志"))
}

@Composable
internal fun SettingSectionCard(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 1.dp,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            content = content
        )
    }
}
