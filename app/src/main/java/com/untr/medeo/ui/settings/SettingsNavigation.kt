package com.untr.medeo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import androidx.hilt.navigation.compose.hiltViewModel
import com.untr.medeo.BuildConfig
import com.untr.medeo.data.local.AppThemeMode
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.untr.medeo.R
import com.untr.medeo.ui.adaptive.AdaptiveWidthBox
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.nav.Routes

internal enum class SettingsCategory(val route: String, val title: String) {
    Appearance("${Routes.SETTINGS}/appearance", "外观"),
    Storage("${Routes.SETTINGS}/storage", "存储与缓存"),
    Diagnostics("${Routes.SETTINGS}/diagnostics", "诊断日志")
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun SettingsScreen(
    windowClass: MedeoWindowClass,
    onOpenHistory: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) = SettingsMenuPage(windowClass) {
    val state = viewModel.uiState
    val settings = state.settings ?: return@SettingsMenuPage
    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
        viewModel.refreshCacheUsage()
        onPauseOrDispose { }
    }
    SettingsGroupTitle("播放与记录")
    Card {
        SuperSwitch(settings.wifiOnlyPlay, viewModel::setWifiOnlyPlay, "仅 Wi-Fi 自动播放")
        SettingsMenuEntry("观看记录", onClick = onOpenHistory)
    }
    SettingsGroupTitle("资源")
    Card {
        val count = state.sources.count { it.id in settings.enabledSourceIds }
        SettingsMenuEntry("规则管理", "已启用 $count / ${state.sources.size}", onOpenRules)
    }
    SettingsGroupTitle("应用")
    Card {
        SettingsMenuEntry("外观", if (settings.themeMode == AppThemeMode.NIGHT) "夜间" else "日间") {
            onOpenCategory(SettingsCategory.Appearance)
        }
        SettingsMenuEntry("存储与缓存", state.cacheUsage?.totalBytes?.toReadableSize()) {
            onOpenCategory(SettingsCategory.Storage)
        }
    }
    SettingsGroupTitle("关于与诊断")
    Card {
        SettingsMenuEntry("诊断日志", if (state.diagnosticLogStatus.enabled) "已开启" else "已关闭") {
            onOpenCategory(SettingsCategory.Diagnostics)
        }
        SettingsMenuEntry("关于软件与更新", BuildConfig.VERSION_NAME, onOpenAbout)
    }
}

private val SettingsPagePadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 8.dp)

@Composable
private fun SettingsMenuPage(
    windowClass: MedeoWindowClass,
    content: @Composable ColumnScope.() -> Unit
) = SettingsPageLayout("设置", windowClass, onBack = null, actions = {}) {
    Column(
        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(SettingsPagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
internal fun SettingsPage(
    title: String,
    windowClass: MedeoWindowClass,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) = SettingsPageLayout(title, windowClass, onBack, actions) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = SettingsPagePadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun SettingsPageLayout(
    title: String,
    windowClass: MedeoWindowClass,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val controller = remember(dark) { ThemeController(if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light) }
    MiuixTheme(controller) {
        AdaptiveWidthBox(windowClass, Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "返回")
                        }
                    }
                    Text(
                        title,
                        Modifier.weight(1f).padding(start = if (onBack == null) 20.dp else 4.dp),
                        style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall
                    )
                    actions()
                }
                content()
            }
        }
    }
}

@Composable
internal fun SettingsMenuEntry(title: String, value: String? = null, onClick: () -> Unit) {
    SuperArrow(title, rightActions = {
        if (value != null) Text(value, Modifier.padding(end = 6.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MaterialTheme.typography.bodyMedium)
    }, onClick = onClick)
}

@Composable
private fun SettingsGroupTitle(title: String) {
    Text(title, Modifier.padding(start = 16.dp, top = 8.dp), color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge)
}
