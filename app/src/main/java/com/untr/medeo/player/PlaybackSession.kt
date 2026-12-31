package com.untr.medeo.player

import android.content.Context
import android.os.Handler
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.untr.medeo.data.net.NetworkSnapshot

internal fun canPreloadNext(remainingMs: Long, bufferedMs: Long, speed: Float, wifiLike: Boolean): Boolean =
    wifiLike && remainingMs in 1..30_000 && bufferedMs >= minOf(remainingMs, (8_000 * speed).toLong())

@UnstableApi
internal class PlaybackSession(
    context: Context,
    sources: DataSource.Factory,
    profile: GpuProfile = deviceGpuProfile(),
    network: () -> NetworkSnapshot
) {
    val meter = PlaybackMeter(DefaultBandwidthMeter.getSingletonInstance(context), network)
    val frames = (sources as? CacheDataSource.Factory)?.cache?.let(::CachedFrames)
    @Volatile var audioDelayMs = 0
    private val preloader: DefaultPreloadManager
    val player: ExoPlayer
    val enhancement: VideoEnhancer
    private var pending: MediaItem? = null
    private var active: MediaItem? = null

    init {
        val builder = DefaultPreloadManager.Builder(context) {
            DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(3_000)
        }.setDataSourceFactory(sources)
            .setBandwidthMeter(meter)
            .setRenderersFactory(object : DefaultRenderersFactory(context) {
                override fun createRenderers(handler: Handler, video: VideoRendererEventListener,
                    audio: AudioRendererEventListener, text: TextOutput, metadata: MetadataOutput): Array<Renderer> {
                    val renderers = super.createRenderers(handler, video, audio, text, metadata)
                    // Audio remains the playback clock. Advance picture and captions for a positive audio delay.
                    for ((i, renderer) in renderers.withIndex()) {
                        if (renderer.trackType == C.TRACK_TYPE_VIDEO || renderer.trackType == C.TRACK_TYPE_TEXT) {
                            val videoTrack = renderer.trackType == C.TRACK_TYPE_VIDEO
                            renderers[i] = object : ForwardingRenderer(renderer) {
                                override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
                                    val lead = if (videoTrack) enhancement.leadUs else 0L
                                    super.render(positionUs + audioDelayMs * 1000L + lead, elapsedRealtimeUs)
                                }
                            }
                        }
                    }
                    return renderers
                }
            }.setEnableDecoderFallback(true))
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(20_000, 60_000, 1_000, 2_500)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build())
        preloader = builder.build()
        player = builder.buildExoPlayer(ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS))
        enhancement = VideoEnhancer(context, player, profile)
        player.addAnalyticsListener(meter.stats)
        frames?.let(player::addAnalyticsListener)
    }

    fun open(url: String, positionMs: Long, speed: Float, play: Boolean) {
        val item = MediaItem.fromUri(url)
        val previous = active
        val prepared = pending?.takeIf { it == item }?.let(preloader::getMediaSource)
        enhancement.beginItem()
        meter.beginItem()
        frames?.reset(url)
        if (prepared != null) {
            player.setMediaSource(prepared, positionMs)
            active = item
            pending = null
        } else {
            preload(null)
            player.setMediaItem(item, positionMs)
            active = null
        }
        previous?.let { preloader.remove(it) }
        player.setPlaybackSpeed(speed)
        player.playWhenReady = play
        player.prepare()
    }

    fun preload(url: String?) {
        val item = url?.let(MediaItem::fromUri)
        if (item == pending) return
        pending?.let { preloader.remove(it) }
        pending = item?.takeUnless { it == player.currentMediaItem }
        pending?.let {
            preloader.add(it, 1)
            preloader.invalidate()
        }
    }

    fun seekTo(positionMs: Long) {
        enhancement.beforeSeek(meter.stats.decoder)
        player.seekTo(positionMs)
    }

    fun release() {
        enhancement.release()
        preloader.release()
        player.release()
    }
}
