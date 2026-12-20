package com.untr.medeo.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import com.untr.medeo.data.local.SourceHealthStatus
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.components.InstantTabItem
import com.untr.medeo.ui.components.InstantTabRow
import com.untr.medeo.ui.components.LoadingState
import com.untr.medeo.ui.components.MedeoButton
import com.untr.medeo.ui.components.MedeoDialog
import com.untr.medeo.ui.components.MedeoSearchField
import com.untr.medeo.ui.components.MedeoTextButton as TextButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun RulesScreen(
    windowClass: MedeoWindowClass,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state = viewModel.uiState
    val settings = state.settings
    val resolver = LocalContext.current.contentResolver
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var exportId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importRule(resolver, uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val source = state.sources.firstOrNull { it.id == exportId }
        if (uri != null && source != null) viewModel.exportRule(source, resolver, uri)
        exportId = null
    }
    val enabledSources = settings?.enabledSourceIds
    var sortByTime by rememberSaveable { mutableStateOf(false) }
    val health = remember(state.sources, state.sourceHealth) {
        state.sources.associate { source ->
            source.id to state.sourceHealth[source.id]?.takeIf {
                it.baseUrl == source.baseUrl || (it.baseUrl == null && !source.isRemote && !source.isLocal)
            }
        }
    }
    val sources = remember(state.sources, query, filter, enabledSources, health, sortByTime) {
        state.sources.filter { source ->
            (source.name.contains(query, true) || source.id.contains(query, true)) &&
                when (filter) {
                    1 -> enabledSources?.contains(source.id) == true
                    2 -> source.isRemote
                    3 -> source.isLocal
                    4 -> health[source.id]?.status == SourceHealthStatus.AVAILABLE
                    5 -> health[source.id]?.status == SourceHealthStatus.UNAVAILABLE
                    6 -> health[source.id] == null
                    else -> true
                }
        }.let { matches ->
            if (sortByTime) matches.sortedBy { health[it.id]?.durationMs ?: Long.MAX_VALUE } else matches
        }
    }
    SettingsPage("规则管理", windowClass, onBack, actions = {
        TextButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
            enabled = !state.refreshingSources
        ) { Text("导入") }
    }) {
        if (settings == null) {
            item { LoadingState("正在加载规则") }
            return@SettingsPage
        }
        item {
            val enabled = state.sources.count { it.id in settings.enabledSourceIds }
            top.yukonga.miuix.kmp.basic.Card {
                SettingsMenuEntry("规则仓库", "已启用 $enabled / ${state.sources.size}", onOpenRepository)
            }
        }
        item {
            SettingSectionCard {
                val batch = state.batch
                val ready = !state.refreshingSources && !state.savingBatch && state.testingSourceIds.isEmpty() && state.sources.isNotEmpty()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("API 连通性", style = MaterialTheme.typography.titleMedium)
                    if (batch?.running == true) {
                        TextButton(onClick = viewModel::cancelBatch) { Text("取消测试") }
                    } else {
                        TextButton(onClick = { viewModel.testAll() }, enabled = ready) { Text("测试全部") }
                    }
                }
                Text("含未启用规则，API 可用不代表视频可播放", style = MaterialTheme.typography.bodySmall)
                if (batch != null) {
                    LinearProgressIndicator(progress = batch.results.size.toFloat() / batch.total,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        BatchCount("已测试", "${batch.results.size}/${batch.total}", MaterialTheme.colorScheme.primary)
                        BatchCount("可用", batch.available.size.toString(), Color(0xFF168A52))
                        BatchCount("不可用", batch.failed.size.toString(), MaterialTheme.colorScheme.error)
                    }
                    if (!batch.running) {
                        val enabled = settings.enabledSourceIds
                        val target = batch.target(enabled, false)
                        if (batch.available.isEmpty()) Text("全部失败，请检查网络，已保留原开关")
                        else if (target == enabled) Text("开关已与测试结果一致")
                        else Text("将开启 ${(target - enabled).size} 条，关闭 ${(enabled - target).size} 条，含手动关闭的可用项",
                            style = MaterialTheme.typography.bodySmall)
                        FlowRow(Modifier.padding(top = 10.dp)) {
                            MedeoButton(onClick = { viewModel.applyBatch() }, enabled = ready && target != enabled) {
                                Text("按结果启停")
                            }
                            TextButton(onClick = { viewModel.applyBatch(closeOnly = true) },
                                enabled = ready && batch.target(enabled, true) != enabled) { Text("仅关闭不可用") }
                        }
                        if (batch.failed.isNotEmpty()) {
                            TextButton(onClick = { viewModel.testAll(retry = true) }, enabled = ready) { Text("重测失败项") }
                        }
                    }
                }
                state.sourceHealthMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (state.undo != null) {
                    TextButton(onClick = { viewModel.applyBatch(undo = true) }, enabled = ready) { Text("撤销上次启停") }
                }
            }
        }
        state.ruleUpdateMessage?.let { message -> item { Text(message, style = MaterialTheme.typography.bodySmall) } }
        item {
            MedeoSearchField(query, { query = it }, "搜索规则名称或 ID")
        }
        item {
            InstantTabRow(
                listOf("全部", "已启用", "远端", "本地", "可用", "不可用", "未测试").mapIndexed { index, label ->
                    InstantTabItem(index.toString(), label)
                },
                filter, { filter = it }
            )
        }
        item {
            TextButton(onClick = { sortByTime = !sortByTime }) {
                Text(if (sortByTime) "耗时从短到长 · 恢复默认" else "按耗时排序")
            }
        }
        if (sources.isEmpty()) item { Text("暂无符合条件的规则", Modifier.padding(vertical = 24.dp)) }
        items(sources, key = { it.id }, contentType = { "rule" }) { source ->
            Column {
                SourceRow(
                    source, source.id in settings.enabledSourceIds, state.sourceHealth[source.id],
                    source.id in state.testingSourceIds,
                    { viewModel.setSourceEnabled(source.id, it) }, { viewModel.testSource(source) },
                    canTest = state.batch?.running != true
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        exportId = source.id
                        exportLauncher.launch("${source.id}.json")
                    }, enabled = !state.refreshingSources) { Text("导出") }
                    if (source.isLocal) {
                        TextButton(onClick = { deleteId = source.id }, enabled = !state.refreshingSources) {
                            Text("删除本地覆盖")
                        }
                    }
                }
            }
        }
    }
    RuleUpdateDialogs(viewModel)
    deleteId?.let { id ->
        MedeoDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("删除本地规则？") },
            text = { Text("删除后将使用同 ID 的远端或内置规则。") },
            confirmButton = { TextButton(onClick = {
                deleteId = null
                viewModel.removeLocalRule(id)
            }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BatchCount(label: String, count: String, tint: Color) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count, color = tint, style = MaterialTheme.typography.titleLarge)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
