package com.untr.medeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.untr.medeo.data.local.WatchProgress
import com.untr.medeo.data.repo.isFinished
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
internal fun WatchCard(
    progress: WatchProgress,
    onOpen: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    loading: Boolean = false,
    onDelete: (() -> Unit)? = null
) {
    val fraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else null
    val large = LocalDensity.current.fontScale > 1.25f
    val colors = MaterialTheme.colorScheme
    val action = when {
        loading -> "正在恢复…"
        progress.isFinished() -> "查看选集"
        else -> "继续观看"
    }
    val resume: @Composable () -> Unit = {
        val prominent = !compact && onDelete == null && !progress.isFinished()
        TextButton(action, onContinue, enabled = !loading, cornerRadius = 24.dp,
            insideMargin = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
            colors = ButtonDefaults.textButtonColors(
                color = if (prominent) colors.primary else colors.primaryContainer,
                textColor = if (prominent) colors.onPrimary else colors.primary
            ))
    }
    Card(modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.weight(1f).clickable(onClick = onOpen),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(rememberMedeoImageRequest(progress.pic), null,
                        Modifier.width(if (compact) 72.dp else 64.dp).aspectRatio(if (compact) 1.3f else 2f / 3f)
                            .clip(RoundedCornerShape(10.dp)).background(colors.surfaceVariant),
                        contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(progress.name, style = MaterialTheme.typography.titleMedium)
                        val suffix = when {
                            progress.isFinished() -> " · 已看完"
                            fraction != null -> " · 已看 ${(fraction * 100).toInt()}%"
                            else -> ""
                        }
                        Text(progress.episodeName + suffix, style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                        if (fraction != null) LinearProgressIndicator(progress = fraction,
                            modifier = Modifier.fillMaxWidth(), height = 5.dp)
                    }
                }
                if (compact && !large) resume()
            }
            if (!compact || large) {
                Row(Modifier.fillMaxWidth().padding(top = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    if (onDelete != null) {
                        MedeoTextButton(onClick = onDelete) { Text("删除记录", color = colors.onSurfaceVariant) }
                    } else {
                        Text(android.text.format.DateFormat.format("MM-dd HH:mm", progress.updatedAt).toString(),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    resume()
                }
            }
        }
    }
}
