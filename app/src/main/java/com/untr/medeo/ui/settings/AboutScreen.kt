package com.untr.medeo.ui.settings

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import com.untr.medeo.BuildConfig
import com.untr.medeo.R
import com.untr.medeo.data.repo.MEDEO_PROJECT_URL
import com.untr.medeo.ui.adaptive.MedeoWindowClass

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun AboutScreen(
    windowClass: MedeoWindowClass,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state = viewModel.uiState
    val context = LocalContext.current
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            .onFailure { viewModel.showUpdateMessage("没有可打开链接的浏览器") }
    }
    SettingsPage("关于软件", windowClass, onBack) {
        item {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(painterResource(R.drawable.ic_medeo_logo_mark), "Medeo", Modifier.size(80.dp))
                Text("Medeo", style = MaterialTheme.typography.headlineLarge)
                Text("${BuildConfig.VERSION_NAME} · ${BuildConfig.VERSION_CODE}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            SettingSectionCard {
                Text("版本更新", style = MaterialTheme.typography.titleMedium)
                Button(onClick = viewModel::checkAppUpdate, enabled = !state.checkingAppUpdate) {
                    Text(if (state.checkingAppUpdate) "正在检查…" else "检查更新")
                }
                state.appUpdateMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                state.availableRelease?.let { release ->
                    Text(release.tag, style = MaterialTheme.typography.titleMedium)
                    release.body?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = { open(release.url) }) { Text("前往下载") }
                }
            }
        }
        item {
            SettingSectionCard {
                Text("开源与反馈", style = MaterialTheme.typography.titleMedium)
                Text("Medeo 采用 MIT License 开源。界面与交互参考 Kazumi，使用 Kotlin 和 Jetpack Compose 独立实现，设置页使用 Miuix（Apache 2.0）。",
                    style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { open(MEDEO_PROJECT_URL) }) { Text("项目主页") }
                TextButton(onClick = { open("$MEDEO_PROJECT_URL/issues") }) { Text("反馈问题") }
                TextButton(onClick = { open("$MEDEO_PROJECT_URL/releases") }) { Text("更新日志") }
                TextButton(onClick = { open("$MEDEO_PROJECT_URL/blob/main/LICENSE") }) { Text("开源许可") }
            }
        }
        item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    "收藏、观看记录与设置保存在本机。Medeo 不收集个人数据，也不提供或托管影视内容。使用数据源前，请确认拥有相应授权。",
                    Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
