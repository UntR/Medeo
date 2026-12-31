package com.untr.medeo.player

import android.content.res.AssetManager
import android.graphics.SurfaceTexture
import android.hardware.DataSpace
import android.opengl.EGL14
import android.opengl.EGLExt
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.TimedValueQueue
import androidx.media3.common.util.UnstableApi
import kotlin.math.abs

// PLK110 on Android 17 composites legacy SDR video without expanding its
// transfer curve. Applying the conversion here lifted a 102 grey to 116.
// Other compositors (including the emulator) need the normal conversion.
internal fun preservesLegacySdr(manufacturer: String, model: String, sdk: Int) =
    sdk == 37 && manufacturer.equals("OnePlus", true) && model.equals("PLK110", true)

internal fun needsSrgbConversion(space: Int, fallback: Boolean, preserveLegacy: Boolean): Boolean {
    // A frame's decoder tag takes precedence over the container, including
    // untagged HLS. Legacy HAL values 0x101..104 are JFIF, BT.601 and BT.709.
    if (space == DataSpace.DATASPACE_UNKNOWN) return fallback
    if (space in 0x101..0x104) return !preserveLegacy
    if (Build.VERSION.SDK_INT < 33) return fallback
    return DataSpace.getTransfer(space) == DataSpace.TRANSFER_SMPTE_170M
}

@UnstableApi
internal class EnhancementRenderer(
    private val assets: AssetManager,
    val plan: EnhancementPlan,
    private val output: Surface,
    private val onFailure: () -> Unit
) {
    // Request the next video frame early enough to compute the midpoint. Return
    // this time on output, without advancing audio, the playback clock or cues.
    val leadUs = if (plan.interpolate) 30_000L else 0L
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("Medeo-GL").apply { start() }
    private val gl = Handler(thread.looper)
    private val matrix = FloatArray(16)
    private val preserveLegacy = preservesLegacySdr(Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT)
    private val clock = FrameClock(plan.input.fps)
    private data class FrameStamp(val ptsUs: Long, val releaseNs: Long)
    private val stamps = TimedValueQueue<FrameStamp>()
    // SurfaceHolder.Callback must not return from surfaceDestroyed while the
    // GL thread is using that window. Shader compilation stays outside the lock.
    private val windowLock = Any()
    private var display = EGL14.EGL_NO_DISPLAY
    private var context = EGL14.EGL_NO_CONTEXT
    private var window = EGL14.EGL_NO_SURFACE
    private var texture = 0
    private var video: SurfaceTexture? = null
    var input: Surface? = null
        private set
    private lateinit var shaders: VideoShaders
    @Volatile private var closed = false
    private var failed = false
    private var lastTimestamp = Long.MIN_VALUE
    private var compare = false
    @Volatile var frames = 0
        private set
    @Volatile var midpoints = 0
        private set
    @Volatile var workNs = 0L
        private set

    fun start(split: Boolean, onReady: (Surface) -> Unit) {
        gl.post {
            guarded {
                display = GlUtil.getDefaultEglDisplay()
                context = GlUtil.createEglContext(EGL14.EGL_NO_CONTEXT, display, 3, GlUtil.EGL_CONFIG_ATTRIBUTES_RGBA_8888)
                synchronized(windowLock) {
                    if (closed) return@post
                    window = GlUtil.createEglSurface(display, output, C.COLOR_TRANSFER_SDR, false)
                    GlUtil.focusEglSurface(display, context, window, plan.width, plan.height)
                }
                shaders = VideoShaders(assets, plan)
                compare = split
                texture = GlUtil.createExternalTexture()
                val source = SurfaceTexture(texture)
                video = source
                source.setDefaultBufferSize(plan.input.width, plan.input.height)
                source.setOnFrameAvailableListener({ guarded { render(it) } }, gl)
                val surface = Surface(source)
                input = surface
                main.post { if (!closed) onReady(surface) }
            }
        }
    }

    // MediaCodec stamps the output SurfaceTexture with the release timestamp.
    // Match by this stamp so a skipped buffer cannot shift subsequent PTS values.
    fun timestamp(ptsUs: Long, releaseNs: Long) {
        if (stamps.size() >= 12) stamps.pollFirst()
        stamps.add(releaseNs, FrameStamp(ptsUs, releaseNs))
    }

    fun reset() {
        stamps.clear()
        gl.post { clock.reset() }
    }

    fun compare(split: Boolean) {
        gl.post {
            guarded {
                compare = split
                if (frames > 0) submit(false, System.nanoTime())
            }
        }
    }

    private fun render(source: SurfaceTexture) {
        source.updateTexImage()
        val timestamp = source.timestamp
        if (timestamp == lastTimestamp) return
        lastTimestamp = timestamp
        val start = System.nanoTime()
        source.getTransformMatrix(matrix)
        val dataSpace = if (Build.VERSION.SDK_INT >= 33) source.dataSpace else 0
        shaders.capture(texture, matrix, needsSrgbConversion(dataSpace, plan.input.sdrVideoTransfer, preserveLegacy))
        // A pre-seek buffer may still arrive after reset. Never consume the
        // next frame's metadata to time an old image.
        val pts = stamps.pollFloor(timestamp + 1_000_000)
            ?.takeIf { abs(it.releaseNs - timestamp) <= 1_000_000 }?.ptsUs
        val scheduled = abs(timestamp - start) < 150_000_000L
        val target = if (scheduled) timestamp + leadUs * 1000 else start
        if (plan.interpolate && pts != null && scheduled) {
            val mid = clock.next(pts, target)
            if (mid != null && mid > System.nanoTime() - 12_000_000) {
                submit(true, mid)
                midpoints++
            }
            submit(false, clock.targetNs)
        } else {
            clock.reset()
            submit(false, target)
        }
        workNs += System.nanoTime() - start
        frames++
    }

    private fun submit(midpoint: Boolean, targetNs: Long) {
        synchronized(windowLock) {
            if (closed) return
            shaders.render(midpoint, compare)
            check(EGLExt.eglPresentationTimeANDROID(display, window, targetNs))
            check(EGL14.eglSwapBuffers(display, window))
        }
    }

    private inline fun guarded(block: () -> Unit) {
        if (closed || failed) return
        try {
            block()
        } catch (_: Exception) {
            failed = true
            main.post { if (!closed) onFailure() }
        }
    }

    // The player must have detached its decoder before its input Surface is released.
    fun close() {
        synchronized(windowLock) {
            if (closed) return
            closed = true
        }
        gl.postAtFrontOfQueue {
            video?.setOnFrameAvailableListener(null)
            input?.release()
            video?.release()
            runCatching { GlUtil.destroyEglContext(display, context) }
            runCatching { GlUtil.destroyEglSurface(display, window) }
            if (display != EGL14.EGL_NO_DISPLAY) runCatching { GlUtil.terminate(display) }
            thread.quit()
        }
    }
}
