package com.untr.medeo.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.components.InstantTabItem
import com.untr.medeo.ui.components.InstantTabRow
import com.untr.medeo.ui.components.LoadingState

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
    val sources = remember(state.sources, query, filter, enabledSources) {
        state.sources.filter { source ->
            (source.name.contains(query, true) || source.id.contains(query, true)) &&
                when (filter) {
                    1 -> enabledSources?.contains(source.id) == true
                    2 -> source.isRemote
                    3 -> source.isLocal
                    else -> true
                }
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
            SettingsMenuEntry("规则仓库", onOpenRepository)
        }
        item {
            Text("已启用 ${state.sources.count { it.id in settings.enabledSourceIds }} 条 · 共 ${state.sources.size} 条",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.ruleUpdateMessage?.let { message -> item { Text(message, style = MaterialTheme.typography.bodySmall) } }
        item {
            OutlinedTextField(query, { query = it }, label = { Text("搜索规则名称或 ID") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        item {
            InstantTabRow(
                listOf("全部", "已启用", "远端", "本地").mapIndexed { index, label ->
                    InstantTabItem(index.toString(), label)
                },
                filter, { filter = it }
            )
        }
        state.sourceHealthMessage?.let { message -> item { Text(message) } }
        if (sources.isEmpty()) item { Text("暂无符合条件的规则", Modifier.padding(vertical = 24.dp)) }
        items(sources, key = { it.id }, contentType = { "rule" }) { source ->
            Column {
                SourceRow(
                    source, source.id in settings.enabledSourceIds, state.sourceHealth[source.id],
                    source.id in state.testingSourceIds,
                    { viewModel.setSourceEnabled(source.id, it) }, { viewModel.testSource(source) }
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
        AlertDialog(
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
