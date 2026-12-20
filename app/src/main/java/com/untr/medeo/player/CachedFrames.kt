package com.untr.medeo.player

import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@UnstableApi
internal class CachedFrames(private val cache: Cache) : AnalyticsListener {
    private data class Segment(val uri: Uri, val key: String, val start: Long, val end: Long)
    private val decoder = Dispatchers.IO.limitedParallelism(1)
    private val segments = ArrayDeque<Segment>()
    private var file: Uri? = null

    fun reset(url: String) {
        segments.clear()
        file = url.toUri()
    }

    override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData) {
        if (mediaLoadData.dataType != C.DATA_TYPE_MEDIA || mediaLoadData.mediaStartTimeMs < 0 ||
            mediaLoadData.mediaEndTimeMs <= mediaLoadData.mediaStartTimeMs ||
            mediaLoadData.trackType == C.TRACK_TYPE_AUDIO) return
        val spec = loadEventInfo.dataSpec
        segments.addLast(Segment(spec.uri, spec.key ?: spec.uri.toString(),
            mediaLoadData.mediaStartTimeMs, mediaLoadData.mediaEndTimeMs))
        if (segments.size > 1200) segments.removeFirst()
    }

    suspend fun frame(time: Long): Bitmap? {
        val uri = file ?: return null
        val segment = segments.lastOrNull { time in it.start until it.end }
            ?: Segment(uri, uri.toString(), 0, Long.MAX_VALUE)
        return withContext(decoder) {
            val size = ContentMetadata.getContentLength(cache.getContentMetadata(segment.key))
            if (size <= 0 || !cache.isCached(segment.key, 0, 1)) return@withContext null
            val source = object : MediaDataSource() {
                override fun getSize() = size
                override fun close() = Unit
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                    if (position !in 0 until size) return -1
                    if (length == 0) return 0
                    // No upstream: a preview cannot trigger a network request.
                    val reader = CacheDataSource.Factory().setCache(cache).createDataSource()
                    return try {
                        reader.open(DataSpec.Builder().setUri(segment.uri).setKey(segment.key).setPosition(position).build())
                        reader.read(buffer, offset, length)
                    } catch (_: IOException) {
                        -1
                    } finally {
                        reader.close()
                    }
                }
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(source)
                val us = if (segment.uri == uri) time * 1000 else -1L
                val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(us, option, 240, 136)
                else retriever.getFrameAtTime(us, option)?.let { it.scale(240, 136) }
            } catch (_: RuntimeException) {
                null // Partial, encrypted or non-standalone segments have no decodable preview.
            } finally {
                try { retriever.release() } catch (_: IOException) { }
            }
        }
    }
}

@UnstableApi
@Composable
internal fun SeekFeedback(frames: CachedFrames?, preview: State<Long?>, duration: Long,
    message: String?, modifier: Modifier) {
    val seconds by remember(preview) { derivedStateOf { preview.value?.div(1000) } }
    val second = seconds
    if (second == null) {
        if (message != null) GestureMessage(message, modifier)
        return
    }
    var bitmap by remember(frames) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(frames, second) {
        bitmap = null
        delay(100)
        bitmap = frames?.frame(second * 1000)
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        bitmap?.let {
            Image(it.asImageBitmap(), "拖动预览", Modifier.width(136.dp).height(76.dp).clip(RoundedCornerShape(10.dp)))
        }
        GestureMessage("${formatPlaybackTime(second * 1000)} / ${formatPlaybackTime(duration)}")
    }
}
