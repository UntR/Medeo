package com.untr.medeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

@Composable
internal fun PosterCard(
    title: String,
    picture: String?,
    modifier: Modifier = Modifier,
    rating: String? = null,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    Column(modifier.clip(RoundedCornerShape(13.dp)).clickable(enabled = !loading, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)) {
            Text(title.take(1), Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            AsyncImage(rememberMedeoImageRequest(picture), null, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop)
            if (rating != null) {
                Surface(Modifier.align(Alignment.BottomEnd).padding(5.dp),
                    shape = RoundedCornerShape(7.dp), color = Color.Black.copy(alpha = 0.68f)) {
                    Text(rating, Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (loading) InfiniteProgressIndicator(modifier = Modifier.align(Alignment.Center).size(28.dp))
        }
        Text(title, Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
