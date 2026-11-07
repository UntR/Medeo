package com.untr.medeo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.untr.medeo.R
import com.untr.medeo.ui.adaptive.AdaptiveWidthBox
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.nav.Routes

internal enum class SettingsCategory(val route: String, val title: String) {
    Playback("${Routes.SETTINGS}/playback", "播放设置"),
    Appearance("${Routes.SETTINGS}/appearance", "外观"),
    Storage("${Routes.SETTINGS}/storage", "存储与缓存"),
    Diagnostics("${Routes.SETTINGS}/diagnostics", "诊断日志")
}

@Composable
internal fun SettingsScreen(
    windowClass: MedeoWindowClass,
    onOpenHistory: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit
) = SettingsMenuPage(windowClass) {
    SettingsGroupTitle("播放与记录")
    SettingsMenuEntry(SettingsCategory.Playback.title) { onOpenCategory(SettingsCategory.Playback) }
    SettingsMenuEntry("观看记录", onOpenHistory)
    SettingsGroupTitle("数据源")
    SettingsMenuEntry("规则管理", onOpenRules)
    SettingsGroupTitle("应用")
    SettingsMenuEntry(SettingsCategory.Appearance.title) { onOpenCategory(SettingsCategory.Appearance) }
    SettingsMenuEntry(SettingsCategory.Storage.title) { onOpenCategory(SettingsCategory.Storage) }
    SettingsGroupTitle("关于与诊断")
    SettingsMenuEntry("关于软件与更新", onOpenAbout)
    SettingsMenuEntry(SettingsCategory.Diagnostics.title) { onOpenCategory(SettingsCategory.Diagnostics) }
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
    AdaptiveWidthBox(windowClass, Modifier.fillMaxSize()) {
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
                    style = MaterialTheme.typography.headlineSmall
                )
                actions()
            }
            content()
        }
    }
}

@Composable
internal fun SettingsMenuEntry(title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(end = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Icon(
            painterResource(R.drawable.ic_arrow_back),
            contentDescription = null,
            modifier = Modifier.rotate(180f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsGroupTitle(title: String) {
    Text(title, Modifier.padding(start = 16.dp, top = 8.dp), color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge)
}
