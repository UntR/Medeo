package com.untr.medeo.player

import android.media.MediaCodecList
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

// Keep Media3's adaptive bandwidth estimator, but count only this player's transfers.
@UnstableApi
internal class PlaybackMeter(
    delegate: DefaultBandwidthMeter,
    val networkSnapshot: () -> com.untr.medeo.data.net.NetworkSnapshot
) : BandwidthMeter by delegate {
    val stats = PlaybackStats()
    var generation by mutableIntStateOf(0)
        private set

    fun beginItem() {
        generation++
        network.set(0)
        cached.set(0)
        stats.reset()
    }

    val network = AtomicLong()
    val cached = AtomicLong()
    private val listener = object : TransferListener by delegate {
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            delegate.onBytesTransferred(source, dataSpec, isNetwork, bytesTransferred)
            (if (isNetwork) network else cached).addAndGet(bytesTransferred.toLong())
        }
    }

    override fun getTransferListener(): TransferListener = listener
}

@UnstableApi
internal class PlaybackStats : AnalyticsListener {
    private var started = 0L
    private var playing = false
    var decoder by mutableStateOf<String?>(null)
        private set
    var firstFrameMs: Long? = null
        private set
    var stalls = 0
        private set

    fun reset() {
        started = SystemClock.elapsedRealtime()
        playing = false
        firstFrameMs = null
        stalls = 0
    }

    override fun onVideoDecoderInitialized(eventTime: EventTime, decoderName: String,
        initializedTimestampMs: Long, initializationDurationMs: Long) {
        decoder = decoderName
    }

    override fun onVideoDecoderReleased(eventTime: EventTime, decoderName: String) {
        if (decoder == decoderName) decoder = null
    }

    override fun onRenderedFirstFrame(eventTime: EventTime, output: Any, renderTimeMs: Long) {
        if (firstFrameMs == null && renderTimeMs >= started) firstFrameMs = renderTimeMs - started
    }

    override fun onPositionDiscontinuity(eventTime: EventTime, oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) playing = false
    }

    override fun onIsPlayingChanged(eventTime: EventTime, isPlaying: Boolean) {
        playing = isPlaying
    }

    override fun onPlaybackStateChanged(eventTime: EventTime, state: Int) {
        if (state == Player.STATE_BUFFERING && playing && firstFrameMs != null) stalls++
    }
}

internal fun cacheShare(cached: Long, network: Long): String =
    if (cached + network == 0L) "--" else "${cached * 100 / (cached + network)}%"

private fun decoderType(name: String): String {
    if (Build.VERSION.SDK_INT < 29) return "--"
    val info = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { it.name == name }
        ?: return "--"
    return when {
        info.isHardwareAccelerated -> "硬解"
        info.isSoftwareOnly -> "软解"
        else -> "--"
    }
}

internal fun transferRate(bytes: Long, elapsedMs: Long): String {
    if (elapsedMs <= 0 || bytes < 0) return "--"
    val kb = bytes * 1000.0 / elapsedMs / 1024
    return if (kb >= 1024) String.format(Locale.ROOT, "%.2f MB/s", kb / 1024)
    else String.format(Locale.ROOT, "%.0f KB/s", kb)
}

internal enum class MonitorMode { Off, Full, Compact }

@UnstableApi
@Composable
internal fun PlaybackMonitor(player: ExoPlayer, meter: PlaybackMeter, enhancement: VideoEnhancer, mode: MonitorMode, modifier: Modifier, panel: Boolean = false) {
    var label by remember(player, mode, meter.generation) { mutableStateOf("--") }
    val decoder = if (mode == MonitorMode.Full) meter.stats.decoder else null
    var acceleration by remember(decoder) { mutableStateOf("--") }
    LaunchedEffect(decoder) {
        if (decoder != null) acceleration = withContext(Dispatchers.Default) { decoderType(decoder) }
    }
    LaunchedEffect(player, mode, meter.generation, decoder, acceleration) {
        var lastTime = SystemClock.elapsedRealtime()
        var lastNetwork = meter.network.get()
        var lastCache = meter.cached.get()
        var previous = player.videoDecoderCounters
        var frames = previous?.renderedOutputBufferCount
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val elapsed = now - lastTime
            val network = meter.network.get()
            val cache = meter.cached.get()
            val rate = transferRate(network - lastNetwork, elapsed)
            val counters = player.videoDecoderCounters
            counters?.ensureUpdated()
            val rendered = counters?.renderedOutputBufferCount
            // onDroppedVideoFrames is batched and may report the previous
            // episode when its renderer stops after beginItem().
            val dropped = counters?.droppedBufferCount
            val fps = if (elapsed > 0 && rendered != null && frames != null && previous === counters && rendered >= frames)
                String.format(Locale.ROOT, "%.1f", (rendered - frames) * 1000.0 / elapsed) else "--"
            val buffer = String.format(Locale.ROOT, "%.1f", player.totalBufferedDuration / 1000.0)
            val format = player.videoFormat
            val status = when {
                mode != MonitorMode.Full -> ""
                !meter.networkSnapshot().online -> if (cache > lastCache) "离线缓存" else "网络断开"
                player.playerError != null -> "播放异常"
                network > lastNetwork -> "网络传输"
                cache > lastCache -> "缓存读取"
                player.playbackState == Player.STATE_BUFFERING -> "缓冲中"
                !player.isPlaying -> "未播放"
                else -> "播放中"
            }
            label = when (mode) {
                MonitorMode.Off -> rate
                MonitorMode.Compact -> "$rate   ·   $fps fps   ·   缓冲 ${buffer}s"
                MonitorMode.Full -> {
                    val size = if (format != null && format.width > 0 && format.height > 0)
                        "${format.width}×${format.height}" else "--"
                    val codec = when (val mime = format?.sampleMimeType) {
                        "video/avc" -> "H.264"
                        "video/hevc" -> "H.265"
                        else -> mime?.substringAfter('/')?.uppercase() ?: "--"
                    }
                    val sourceFps = (format?.frameRate?.takeIf { it > 0 } ?: enhancement.inputFps)
                        ?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "--"
                    val stats = meter.stats
                    "ExoPlayer ${MediaLibraryInfo.VERSION}  ·  $acceleration  ${decoder ?: "--"}\n" +
                        "$status  $rate  ·  缓冲 ${buffer}s  ·  缓存 ${cacheShare(cache, network)}\n" +
                        "$size  $codec  ·  ${player.playbackParameters.speed}×\n" +
                        "片源 $sourceFps  ·  解码 $fps fps  ·  丢帧 ${dropped ?: "--"}\n" +
                        "首帧 ${stats.firstFrameMs?.let { "${it}ms" } ?: "--"}  ·  卡顿 ${stats.stalls} 次" +
                        if (enhancement.settings.enabled) "\n" + enhancement.metrics.ifEmpty { enhancement.status } else ""
                }
            }
            previous = counters
            frames = rendered
            lastNetwork = network
            lastCache = cache
            lastTime = now
            delay(1000)
        }
    }
    Surface(
        modifier = modifier.heightIn(max = if (panel && !enhancement.settings.enabled) 136.dp else 164.dp),
        color = if (panel) MaterialTheme.colorScheme.surface else Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(label, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
            color = if (panel) MaterialTheme.colorScheme.onSurface else Color.White,
            fontSize = 12.sp, lineHeight = 18.sp)
    }
}
