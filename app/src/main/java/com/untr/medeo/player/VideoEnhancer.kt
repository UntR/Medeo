package com.untr.medeo.player

import android.content.Context
import android.media.MediaCodecInfo.CodecProfileLevel
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.CodecSpecificDataUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoTimeoutException
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import androidx.media3.ui.PlayerView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun deviceGpuProfile() = gpuProfile(
    if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL} ${Build.HARDWARE}"
    else Build.HARDWARE
)

// The manifest can identify a high-bit-depth profile before the decoder
// supplies ColorInfo. Keep those streams on the original display path.
@UnstableApi
internal fun Format.enhancementBypassReason(): String? {
    if (drmInitData != null || cryptoType != C.CRYPTO_TYPE_NONE) return "受保护视频"
    if (rotationDegrees != 0) return "片源带旋转信息"
    val color = colorInfo
    val sdrOnly = "仅支持 8 位 SDR 视频"
    if (ColorInfo.isTransferHdr(color) || color?.hdrStaticInfo != null ||
        color?.colorSpace == C.COLOR_SPACE_BT2020 || (color?.lumaBitdepth ?: 8) > 8 ||
        (color?.chromaBitdepth ?: 8) > 8 || sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) return sdrOnly
    val profile = CodecSpecificDataUtil.getCodecProfileAndLevel(this)?.first ?: return null
    val highDepth = when (sampleMimeType) {
        MimeTypes.VIDEO_H265 -> profile == CodecProfileLevel.HEVCProfileMain10
        MimeTypes.VIDEO_AV1 -> Build.VERSION.SDK_INT < 29 || profile != CodecProfileLevel.AV1ProfileMain8
        MimeTypes.VIDEO_VP9 -> profile == CodecProfileLevel.VP9Profile2 || profile == CodecProfileLevel.VP9Profile3
        MimeTypes.VIDEO_H264 -> profile == CodecProfileLevel.AVCProfileHigh10
        else -> false
    }
    return if (highDepth) sdrOnly else null
}

@UnstableApi
internal class VideoEnhancer(
    context: Context,
    private val player: ExoPlayer,
    val profile: GpuProfile
) : Player.Listener, AnalyticsListener, SurfaceHolder.Callback {
    private val main = Handler(Looper.getMainLooper())
    private val power = context.getSystemService(PowerManager::class.java)
    private val assets = context.assets
    private var direct: SurfaceView? = null
    // A fixed-rate source can make Display.refreshRate report the app's 30 Hz
    // vsync even on a 60 Hz screen. Using it here would keep switching outputs.
    private val displayHz get() = direct?.display?.mode?.refreshRate ?: 0f
    private var overlay: SurfaceView? = null
    private var pending: EnhancementRenderer? = null
    @Volatile private var active: EnhancementRenderer? = null
    val leadUs get() = active?.leadUs ?: 0L
    private var input: VideoInput? = null
    val inputFps get() = input?.fps?.takeIf { settings.enabled && it > 0 }
    private var pip = false
    private var zoom = 1f
    private var switchingOutput = false
    private var outputError: PlaybackException? = null
    private var recovering = false
    private var released = false
    private var plan: EnhancementPlan? = null
    private class RateProbe(val format: Format) {
        val cadence = SourceCadence()
    }
    @Volatile private var detector: RateProbe? = null
    private val metadata = VideoFrameMetadataListener { pts, release, format, _ ->
        active?.timestamp(pts, release)
        // A decoder can still be draining frames from the previous HLS variant.
        detector?.takeIf { it.format == format }?.let { source ->
            source.cadence.sample(pts)?.let { fps ->
                main.post {
                    if (detector === source) {
                        detector = null
                        // Rounding PTS to microseconds must not recreate an output.
                        val previous = input ?: return@post
                        if (abs(previous.fps - fps) < 0.01f && canDouble(previous.fps) == canDouble(fps)) return@post
                        input = previous.copy(fps = fps)
                        refresh()
                    }
                }
            }
        }
    }

    var settings by mutableStateOf(EnhancementSettings())
        private set
    var status by mutableStateOf("原画")
        private set
    var notice by mutableStateOf<String?>(null)
    var metrics by mutableStateOf("")
        private set
    private val layout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> main.post { refresh() } }

    init {
        player.addListener(this)
        player.addAnalyticsListener(this)
    }

    fun bind(view: PlayerView, inPip: Boolean, scale: Float = 1f) {
        val surface = view.videoSurfaceView as? SurfaceView ?: return
        if (surface === direct && inPip == pip && scale == zoom) return
        if (surface !== direct) {
            detach()
            direct = surface
            surface.addOnLayoutChangeListener(layout)
        }
        pip = inPip
        zoom = scale
        refresh()
    }

    fun detach(view: PlayerView? = null) {
        if (view != null && view.videoSurfaceView !== direct) return
        stop(restore = false)
        direct?.removeOnLayoutChangeListener(layout)
        direct = null
    }

    fun configure(next: EnhancementSettings) {
        if (settings.enabled != next.enabled) {
            if (next.enabled) {
                player.setVideoFrameMetadataListener(metadata)
                updateFormat(player.videoFormat)
                main.postDelayed(watch, 1000)
            } else {
                player.clearVideoFrameMetadataListener(metadata)
                input = null
                detector = null
                main.removeCallbacks(watch)
            }
        }
        if (settings.compare != next.compare) pending?.compare(next.compare)
        settings = next
        refresh()
    }

    private fun updateFormat(format: Format?) {
        input = format?.let {
            val reason = it.enhancementBypassReason()
            // Keep the measured rate while rechecking a bitrate-only change.
            val sameSize = input?.takeIf { old ->
                old.width == it.width && old.height == it.height && old.bypassReason == reason
            }
            val fps = if (it.frameRate <= 0 && sameSize != null) sameSize.fps else it.frameRate
            val transfer = it.colorInfo?.colorTransfer ?: Format.NO_VALUE
            val videoTransfer = transfer == C.COLOR_TRANSFER_SDR || transfer == Format.NO_VALUE
            VideoInput(it.width, it.height, fps, reason, videoTransfer)
        }
        detectRate(format)
    }

    private fun detectRate(format: Format?) {
        // Media3 can skip frames at high playback speeds before the metadata callback.
        detector = if (format != null && format.frameRate <= 0 && player.playbackParameters.speed == 1f)
            RateProbe(format) else null
    }

    override fun onVideoInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?) {
        if (!settings.enabled) return
        updateFormat(format)
        active?.reset()
        refresh()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        active?.reset()
        resetSample()
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        if (!settings.enabled) return
        detectRate(player.videoFormat)
        refresh()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        active?.reset()
        resetSample()
        if (isPlaying && settings.enabled) refresh()
        overlay?.holder?.surface?.let(::updateFrameRate)
    }

    fun beforeSeek(decoder: String?) {
        // Media3 b/362904942: flushing these decoders on a SurfaceTexture can
        // corrupt its queue. Media3's built-in guard only covers its own VideoSink.
        if (active == null || decoder != "c2.mtk.avc.decoder" && decoder != "c2.mtk.hevc.decoder" &&
            decoder != "c2.mtk.vp9.decoder") return
        stop()
        // The seek is queued on the playback thread before the next surface.
        main.post { refresh() }
    }

    fun beginItem() {
        input = null
        recovering = false
        outputError = null
        detector = null
        stop()
    }

    private fun refresh() {
        if (released) return
        val base = direct
        val hot = settings.enabled && Build.VERSION.SDK_INT >= 29 &&
            power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        val decision = enhancementPlan(settings, profile, input,
            ((base?.width ?: 0) * zoom).roundToInt(), ((base?.height ?: 0) * zoom).roundToInt(),
            displayHz, player.playbackParameters.speed, pip, hot)
        if (hot) return fallback(decision.reason)
        val next = decision.plan
        val current = active?.plan
        // Media3 renders a new first frame even when paused on each change of
        // output. Keep the paused image for comparison until playback resumes.
        if (next != null && current != null && next != current && next.input == current.input &&
            !player.playWhenReady && player.playbackState == Player.STATE_READY) {
            status = "${current.label} · 继续播放后切换"
            return
        }
        val label = when {
            next == null -> "原画"
            active?.plan != next -> "正在启动"
            else -> next.label
        }
        status = if (decision.reason.isEmpty()) label else "$label · ${decision.reason}"
        if (next == plan) return
        stop()
        if (base == null || next == null) return
        val frame = base.parent as? ViewGroup ?: return
        plan = next
        // A second display surface avoids connecting EGL and the decoder to the
        // same BufferQueue. Both surfaces share PlayerView's aspect and subtitle layout.
        val view = SurfaceView(base.context)
        overlay = view
        if (Build.VERSION.SDK_INT >= 34) {
            view.setSurfaceLifecycle(SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT)
        }
        view.setZOrderMediaOverlay(true)
        view.holder.setFixedSize(next.width, next.height)
        view.holder.addCallback(this)
        frame.addView(view, frame.indexOfChild(base) + 1)
    }

    private fun updateFrameRate(surface: Surface) {
        val target = plan ?: return
        val rate = target.input.fps * if (target.interpolate) 2 else 1
        if (Build.VERSION.SDK_INT >= 30 && rate > 0 && surface.isValid) {
            runCatching {
                surface.setFrameRate(if (player.isPlaying) rate else 0f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val target = plan ?: return
        if (overlay?.holder !== holder) return
        updateFrameRate(holder.surface)
        val renderer = EnhancementRenderer(assets, target, holder.surface) {
            fallback("图形处理失败")
        }
        pending = renderer
        renderer.start(settings.compare) { surface ->
            if (pending !== renderer || !holder.surface.isValid) return@start
            active = renderer
            resetSample()
            switchOutput { player.setVideoSurface(surface) }
            refresh()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        if (overlay?.holder === holder) disconnect(restore = true)
    }

    private inline fun switchOutput(change: () -> Unit) {
        val before = player.playerError
        switchingOutput = true
        try {
            change()
        } finally {
            // Media3 may queue a nested error until its current listener returns.
            if (player.playerError !== before) outputError = player.playerError
            switchingOutput = false
        }
    }

    private fun disconnect(restore: Boolean) {
        active?.let { old ->
            active = null
            // A replacement PlayerView may already own the output during rotation.
            switchOutput {
                if (restore) player.setVideoSurfaceView(direct)
                else player.clearVideoSurface(old.input)
            }
        }
        pending?.close()
        pending = null
        metrics = ""
    }

    private fun stop(restore: Boolean = true) {
        disconnect(restore)
        plan = null
        overlay?.let {
            it.holder.removeCallback(this)
            (it.parent as? ViewGroup)?.removeView(it)
            overlay = null
        }
    }

    private fun fallback(reason: String) {
        configure(EnhancementSettings())
        notice = "$reason，已恢复原画"
        status = "原画 · $reason"
    }

    fun recover(error: PlaybackException): Boolean {
        val duringSwitch = switchingOutput || outputError === error
        if (released || active == null && !duringSwitch) return false
        val surfaceTimeout = (error.cause as? ExoTimeoutException)?.timeoutOperation ==
            ExoTimeoutException.TIMEOUT_OPERATION_DETACH_SURFACE
        val videoError = (error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType?.startsWith("video/") == true
        val decodeError = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        if (!surfaceTimeout && !(videoError && decodeError) &&
            !(duringSwitch && error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK)) return false
        if (recovering) return true
        recovering = true
        // Detach timeouts can be delivered synchronously inside setVideoSurface.
        // Finish that call first. Retry only the failing item, once, on direct output.
        main.post {
            if (!released && recovering && player.playerError === error) {
                fallback("增强输出不可用")
                player.prepare()
            }
            recovering = false
        }
        return true
    }

    private var since = 0L
    private var beforeFrames = 0
    private var beforeMid = 0
    private var beforeTime = 0L
    private var beforeDrops = 0
    private var slowSeconds = 0
    private val watch = object : Runnable {
        override fun run() {
            if (!settings.enabled || released) return
            refresh()
            active?.let { sample(it) }
            if (settings.enabled) main.postDelayed(this, 1000)
        }
    }

    private fun resetSample() {
        slowSeconds = 0
        since = 0L
        metrics = ""
    }

    private fun sample(renderer: EnhancementRenderer) {
        if (!player.isPlaying) return
        val now = SystemClock.elapsedRealtime()
        val frames = renderer.frames
        val mid = renderer.midpoints
        val time = renderer.workNs
        val counters = player.videoDecoderCounters
        counters?.ensureUpdated()
        val drops = counters?.droppedBufferCount ?: 0
        val elapsed = now - since
        if (since != 0L && elapsed >= 500) {
            val source = frames - beforeFrames
            val extra = mid - beforeMid
            val count = source + extra
            val p = renderer.plan
            val submission = if (source > 0) String.format(Locale.ROOT, "%.1f ms", (time - beforeTime) / 1e6 / source) else "--"
            metrics = String.format(Locale.ROOT,
                "%s %d×%d · 屏幕 %.1f Hz\n提交 %.1f fps · 插入 %.1f · 含等待 %s",
                p.label, p.width, p.height, displayHz, count * 1000f / elapsed, extra * 1000f / elapsed,
                submission)
            val slow = source == 0 || source < p.input.fps * elapsed / 1250 ||
                drops - beforeDrops > source / 8 || p.interpolate && extra < source * 0.7f
            slowSeconds = if (slow) slowSeconds + 1 else 0
            if (slowSeconds >= 3) {
                val reduced = p.reduce(settings)
                if (!reduced.enabled) fallback("持续掉帧")
                else {
                    configure(reduced)
                    notice = if (p.quality) "持续掉帧，已切换到效率档" else "持续掉帧，已暂停补帧"
                }
            }
        }
        since = now
        beforeFrames = frames
        beforeMid = mid
        beforeTime = time
        beforeDrops = drops
    }

    fun release() {
        released = true
        if (settings.enabled) player.clearVideoFrameMetadataListener(metadata)
        player.removeListener(this)
        player.removeAnalyticsListener(this)
        main.removeCallbacksAndMessages(null)
        detach()
    }
}
