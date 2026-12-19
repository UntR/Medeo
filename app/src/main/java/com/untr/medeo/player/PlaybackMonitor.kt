package com.untr.medeo.player

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay

// Keep Media3's adaptive bandwidth estimator, but count only this player's transfers.
@UnstableApi
internal class PlaybackMeter(
    delegate: DefaultBandwidthMeter,
    val networkSnapshot: () -> com.untr.medeo.data.net.NetworkSnapshot
) : BandwidthMeter by delegate {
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

internal fun transferRate(bytes: Long, elapsedMs: Long): String {
    if (elapsedMs <= 0 || bytes < 0) return "--"
    val kb = bytes * 1000.0 / elapsedMs / 1024
    return if (kb >= 1024) String.format(Locale.ROOT, "%.2f MB/s", kb / 1024)
    else String.format(Locale.ROOT, "%.0f KB/s", kb)
}

internal enum class MonitorMode { Off, Full, Compact }

@UnstableApi
@Composable
internal fun PlaybackMonitor(player: ExoPlayer, meter: PlaybackMeter, mode: MonitorMode, modifier: Modifier) {
    var label by remember(player, mode) { mutableStateOf("--") }
    LaunchedEffect(player, mode) {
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
            val fps = if (elapsed > 0 && rendered != null && frames != null && previous === counters && rendered >= frames)
                String.format(Locale.ROOT, "%.1f", (rendered - frames) * 1000.0 / elapsed) else "--"
            val buffer = player.totalBufferedDuration / 1000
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
                    val codec = format?.sampleMimeType?.substringAfter('/')?.uppercase() ?: "--"
                    val sourceFps = format?.frameRate?.takeIf { it > 0 }?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "--"
                    "$status  $rate  ·  缓冲 ${buffer}s\n" +
                        "$size  $codec  ·  ${player.playbackParameters.speed}×\n" +
                        "片源 $sourceFps  ·  渲染 $fps fps  ·  丢帧 ${counters?.droppedBufferCount ?: "--"}"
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
    Text(label, modifier.background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 5.dp), color = Color.White, fontSize = 12.sp, lineHeight = 16.sp)
}
