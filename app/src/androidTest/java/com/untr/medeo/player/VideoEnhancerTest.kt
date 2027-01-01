package com.untr.medeo.player

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import com.untr.medeo.data.net.NetworkSnapshot
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@UnstableApi
class VideoEnhancerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var session: PlaybackSession
    private lateinit var view: PlayerView
    private val inserted = Regex("插入 [1-9]")

    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    private fun await(description: String, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 8000
        while (SystemClock.elapsedRealtime() < end) {
            var ready = false
            main { ready = check() }
            if (ready) return
            SystemClock.sleep(50)
        }
        fail("Timeout waiting for $description")
    }

    private fun withVideo(context: Context = compose.activity, test: () -> Unit) {
        val activity = compose.activity
        val file = File.createTempFile("motion", ".mp4", activity.cacheDir)
        try {
            makeVideo(file)
            main {
                session = PlaybackSession(context, DefaultDataSource.Factory(activity)) { NetworkSnapshot.Offline }
                view = PlayerView(activity).apply { useController = false; player = session.player }
                activity.setContentView(view)
                session.enhancement.bind(view, false)
                session.open(file.toURI().toString(), 0, 1f, true)
            }
            test()
        } finally {
            main {
                if (::view.isInitialized) view.player = null
                if (::session.isInitialized) session.release()
            }
            file.delete()
        }
    }

    @Test fun missingShaderKeepsDirectPlaybackAndPosition() {
        // System assets have no app shaders, forcing a real GL startup error.
        val missing = object : ContextWrapper(compose.activity) {
            override fun getAssets() = Resources.getSystem().assets
        }
        withVideo(missing) {
            val player = session.player
            val e = session.enhancement
            await("original") { player.isPlaying && player.currentPosition > 700 }
            var start = 0L
            main {
                start = player.currentPosition
                e.configure(EnhancementSettings(upscale = true))
            }
            await("fallback") { !e.settings.enabled && e.notice != null }
            main {
                assertEquals(0L, e.leadUs)
                assertNull(player.playerError)
                assertTrue(player.currentPosition >= start)
            }
            await("continued playback") { player.isPlaying && player.currentPosition > start + 300 }
            assertFrame(view.videoSurfaceView as SurfaceView)
        }
    }

    @Test fun avoidToneMappingOrProcessingProtectedAndRotatedContent() {
        val base = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_AV1).setCodecs("av01.0.08M.08").build()
        if (Build.VERSION.SDK_INT >= 29) assertNull(base.enhancementBypassReason())
        val tenBit = listOf(
            base.buildUpon().setCodecs("av01.0.08M.10").build(),
            base.buildUpon().setSampleMimeType(MimeTypes.VIDEO_H265).setCodecs("hvc1.2.4.L120.B0").build(),
            base.buildUpon().setSampleMimeType(MimeTypes.VIDEO_VP9).setCodecs("vp09.02.41.10").build(),
            base.buildUpon().setColorInfo(ColorInfo.Builder().setChromaBitdepth(10).build()).build(),
            base.buildUpon().setColorInfo(ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_HLG).build()).build()
        )
        tenBit.forEach { assertNotNull(it.toString(), it.enhancementBypassReason()) }
        assertNotNull(base.buildUpon().setRotationDegrees(90).build().enhancementBypassReason())
        assertNotNull(base.buildUpon().setCryptoType(C.CRYPTO_TYPE_FRAMEWORK).build().enhancementBypassReason())
    }

    @Test fun pauseSwitchSeekResumeAndRestoreDirectSurface() = withVideo {
        val player = session.player
        val e = session.enhancement
        val both = EnhancementSettings(true, true, EnhancementLevel.Fast)
        // Allow Surface.setFrameRate(30) to change the app's vsync rate.
        // The active display mode can still show 60 fps.
        await("original") { player.isPlaying && player.currentPosition > 1500 }
        main {
            assertEquals(0L, e.leadUs)
            e.configure(both)
        }
        await("enhanced output") { e.leadUs > 0 && inserted.containsMatchIn(e.metrics) }
        var position = 0L
        main {
            assertFalse(e.recover(PlaybackException("source", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)))
            player.pause()
        }
        SystemClock.sleep(200)
        main {
            position = player.currentPosition
            e.configure(both.copy(level = EnhancementLevel.Quality))
        }
        await("frozen renderer") { e.status.contains("继续播放后切换") && player.playbackState == Player.STATE_READY }
        SystemClock.sleep(400)
        lateinit var overlay: SurfaceView
        main {
            assertFalse(player.playWhenReady)
            assertTrue(kotlin.math.abs(position - player.currentPosition) < 40)
            val base = view.videoSurfaceView as SurfaceView
            val frame = base.parent as ViewGroup
            overlay = frame.getChildAt(frame.indexOfChild(base) + 1) as SurfaceView
        }
        assertFrame(overlay)
        main {
            session.seekTo(5000)
            player.setPlaybackSpeed(2f)
            assertEquals(0L, e.leadUs)
            player.play()
        }
        await("2x direct playback") { player.isPlaying && player.currentPosition > 5400 }
        main { player.setPlaybackSpeed(1f) }
        await("enhancement resumes") { inserted.containsMatchIn(e.metrics) && player.currentPosition > 6000 }
        main {
            e.bind(view, true)
            assertEquals(0L, e.leadUs)
            e.bind(view, false)
        }
        await("leave picture-in-picture") { e.leadUs > 0 && player.isPlaying }
        main {
            e.configure(EnhancementSettings())
            assertEquals(0L, e.leadUs)
            assertNull(player.playerError)
        }
        await("direct output") { player.currentPosition > 6700 && player.isPlaying }
        assertFrame(view.videoSurfaceView as SurfaceView)
    }

    @Test fun seekOnAffectedDecoderReturnsToDirectBeforeFlushAndResumesInterpolation() = withVideo {
        val player = session.player
        val e = session.enhancement
        main { e.configure(EnhancementSettings(true, true)) }
        await("interpolation") { inserted.containsMatchIn(e.metrics) }
        main {
            e.beforeSeek("c2.android.avc.decoder")
            assertTrue(e.leadUs > 0)
            e.beforeSeek("c2.mtk.avc.decoder")
            assertEquals(0L, e.leadUs)
            assertTrue(e.settings.enabled)
            player.seekTo(5000)
        }
        await("interpolation after seek") { player.currentPosition > 5500 && inserted.containsMatchIn(e.metrics) }
    }

    @Test fun zoomCanMakeAnOtherwiseSmallViewportEligibleForUpscaling() = withVideo {
        val e = session.enhancement
        await("video") { session.player.isPlaying }
        main {
            view.layoutParams = view.layoutParams.apply { width = 120; height = 72 }
            e.configure(EnhancementSettings(upscale = true))
        }
        await("original") { e.status.contains("缩小画面时暂停超分") }
        main { e.bind(view, false, 160f / 120f) }
        await("source resolution") { e.metrics.contains("160×96") && e.status.startsWith("空间超分") }
        main { e.bind(view, false, 2f) }
        await("zoomed output") { e.metrics.contains("240×144") }
        main { e.bind(view, false, 1f) }
        await("unzoomed") { e.status.contains("缩小画面时暂停超分") && e.metrics.isEmpty() }
    }

    @Test fun pausedLevelChangesKeepTheSameVideoFrame() = withVideo {
        val player = session.player
        val e = session.enhancement
        val both = EnhancementSettings(true, true, EnhancementLevel.Fast)
        main { e.configure(both) }
        await("enhanced output") { player.isPlaying && e.metrics.isNotEmpty() && e.leadUs > 0 }
        main { player.pause() }
        SystemClock.sleep(300)
        fun sample(): Int {
            lateinit var output: SurfaceView
            main {
                val base = view.videoSurfaceView as SurfaceView
                val parent = base.parent as ViewGroup
                output = parent.getChildAt(parent.indexOfChild(base) + 1) as SurfaceView
            }
            return assertFrame(output)
        }
        val before = sample()
        for (level in listOf(EnhancementLevel.Quality, EnhancementLevel.Fast, EnhancementLevel.Quality)) {
            main { e.configure(both.copy(level = level, compare = true)) }
            SystemClock.sleep(350)
            val after = sample()
            assertEquals("the source ramp moves four luma values per frame", before.toDouble(), after.toDouble(), 2.0)
        }
        main { player.play() }
        await("quality on resume") { e.metrics.contains("质量") && player.isPlaying }
    }

    private fun assertFrame(view: SurfaceView): Int {
        val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
        val ready = CountDownLatch(1)
        var result = -1
        PixelCopy.request(view, bitmap, { result = it; ready.countDown() }, Handler(Looper.getMainLooper()))
        assertTrue(ready.await(3, TimeUnit.SECONDS))
        assertEquals(PixelCopy.SUCCESS, result)
        assertTrue("black video", (0 until 32).any { bitmap.getPixel(it, 8) and 255 > 60 })
        return bitmap.getPixel(5, 8) and 255
    }

    // Generate a moving grayscale test pattern, so the test runs offline without fixtures.
    private fun makeVideo(file: File) {
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 160, 96).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 250_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val info = MediaCodec.BufferInfo()
            var track = -1
            var frame = 0
            val pixels = ByteArray(160 * 96 * 3 / 2) { 128.toByte() }
            val deadline = SystemClock.elapsedRealtime() + 15000
            while (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
                check(SystemClock.elapsedRealtime() < deadline)
                val index = if (frame <= 360) encoder.dequeueInputBuffer(1000) else -1
                if (index >= 0) {
                    for (i in 0 until 160 * 96) pixels[i] = (40 + (i % 160 + frame * 4) % 160).toByte()
                    encoder.getInputBuffer(index)!!.put(pixels)
                    encoder.queueInputBuffer(index, 0, pixels.size, frame * 1_000_000L / 30,
                        if (frame == 360) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    frame++
                }
                val out = encoder.dequeueOutputBuffer(info, 1000)
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                } else if (out >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0)
                        muxer.writeSampleData(track, encoder.getOutputBuffer(out)!!, info)
                    encoder.releaseOutputBuffer(out, false)
                }
            }
            muxer.stop()
        } finally {
            encoder.release()
            muxer.release()
        }
    }
}
