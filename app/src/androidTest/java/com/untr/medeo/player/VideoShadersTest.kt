package com.untr.medeo.player

import android.graphics.Color
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.hardware.DataSpace
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES30
import android.view.Surface
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@UnstableApi
@RunWith(AndroidJUnit4::class)
class VideoShadersTest {
    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun explicitTransferTagsRemainAuthoritativeOnBothCompositors() {
        for (preserve in listOf(true, false)) {
            assertFalse(needsSrgbConversion(DataSpace.DATASPACE_SRGB, true, preserve))
            assertTrue(needsSrgbConversion(DataSpace.DATASPACE_BT709, false, preserve))
            assertTrue(needsSrgbConversion(DataSpace.DATASPACE_BT601_525, false, preserve))
            assertTrue(needsSrgbConversion(DataSpace.DATASPACE_JFIF, false, preserve))
        }
    }

    private fun withGl(block: () -> Unit) {
        val display = GlUtil.getDefaultEglDisplay()
        val attrs = GlUtil.EGL_CONFIG_ATTRIBUTES_RGBA_8888
        val context = GlUtil.createEglContext(EGL14.EGL_NO_CONTEXT, display, 3, attrs)
        val configs = arrayOfNulls<EGLConfig>(1)
        check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, IntArray(1), 0))
        val dimensions = intArrayOf(EGL14.EGL_WIDTH, 320, EGL14.EGL_HEIGHT, 180, EGL14.EGL_NONE)
        val window = EGL14.eglCreatePbufferSurface(display, configs[0], dimensions, 0)
        try {
            GlUtil.focusEglSurface(display, context, window, 320, 180)
            block()
        } finally {
            GlUtil.destroyEglContext(display, context)
            GlUtil.destroyEglSurface(display, window)
            GlUtil.terminate(display)
        }
    }

    @Test fun realShadersReconstructDetailMotionAndCutsOnBothProfiles() = withGl {
        verifyPaddedCapture()
        for (chip in listOf("SM8450", "SM8850", "MT6983", "MT6991")) {
            verify(chip)
            verifyCrossingAndFade(chip)
        }
    }

    // Two identical moving objects must not create a third one in the gap.
    // The gap is grey in both input frames and throughout the true motion.
    @Test fun repeatedEdgesDoNotFlashWithBothEffectsEnabled() = withGl {
        val texture = GlUtil.createExternalTexture()
        val source = SurfaceTexture(texture).apply { setDefaultBufferSize(256, 40) }
        val surface = Surface(source)
        val paint = Paint()
        val matrix = FloatArray(16)
        val pixels = ByteBuffer.allocateDirect(320 * 50 * 4)
        try {
            for (chip in listOf("SM8450", "SM8850", "MT6983", "MT6991")) {
                val plan = enhancementPlan(EnhancementSettings(true, true), gpuProfile(chip),
                    VideoInput(256, 40, 25f), 320, 50, 60f, 1f, false, false).plan!!
                val shaders = VideoShaders(InstrumentationRegistry.getInstrumentation().targetContext.assets, plan)
                for (center in listOf(125, 128)) for (background in listOf(164, 91)) for (shift in listOf(-12, -6, 6)) {
                    paint.color = if (background == 164) Color.BLACK else Color.WHITE
                    for (offset in listOf(0, shift)) {
                        val canvas = surface.lockCanvas(null)
                        canvas.drawColor(Color.rgb(background, background, background))
                        for (x in listOf(center - 14 + offset, center + 14 - shift + offset)) {
                            canvas.drawRect(x - 2f, 0f, x + 3f, 40f, paint)
                        }
                        surface.unlockCanvasAndPost(canvas)
                        source.updateTexImage()
                        source.getTransformMatrix(matrix)
                        shaders.capture(texture, matrix, false)
                    }
                    shaders.render(true, false)
                    GLES30.glReadPixels(0, 0, 320, 50, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
                    GlUtil.checkGlError()
                    val error = (0 until 50).maxOf { y ->
                        (-4..4).maxOf { x ->
                            val sample = pixels.get((y * 320 + center * 5 / 4 + x) * 4).toInt() and 255
                            abs(sample - background)
                        }
                    }
                    assertTrue("$chip center=$center shift=$shift background=$background changed gap by $error", error < 48)
                }
            }
        } finally {
            surface.release()
            source.release()
        }
    }

    @Test fun restoredEdgesKeepTheirColorAndStayMonotone() = withGl {
        verifyEdge(listOf(80, 80, 88, 108, 148, 168, 176, 176), 1)
        // At 3x the output samples both texel centers and the two phases between them.
        verifyEdge(listOf(54, 54, 54, 66, 173, 186, 186, 186), 3)
        // A nearly flat pair between steeper sections must not become a dark stripe.
        verifyEdge(listOf(55, 55, 55, 71, 72, 171, 171, 171), 3)
        verifyEdge(listOf(49, 49, 49, 86, 88, 107, 107, 107), 3)
    }

    private fun verifyEdge(levels: List<Int>, scale: Int) {
        val texture = GlUtil.createExternalTexture()
        val source = SurfaceTexture(texture).apply { setDefaultBufferSize(96, 48) }
        val surface = Surface(source)
        try {
            val canvas = surface.lockCanvas(null)
            val paint = Paint()
            // Two faint one-pixel strokes of opposite polarity and a sharp one.
            val strokes = listOf(100, 130, 100, 130, 100, 130, 100, 200, 100)
            for (x in 0 until 96) {
                val v = strokes.getOrNull(x % 48 - 8) ?: levels[(x % 48 - 20).coerceIn(levels.indices)]
                paint.color = Color.rgb(v + 18, v, v - 24)
                canvas.drawRect(x.toFloat(), 0f, x + 1f, 48f, paint)
            }
            surface.unlockCanvasAndPost(canvas)
            source.updateTexImage()
            val matrix = FloatArray(16)
            source.getTransformMatrix(matrix)
            for (quality in listOf(false, true)) {
                val plan = EnhancementPlan(VideoInput(96, 48, 25f), 96 * scale, 48 * scale, true, false, quality, 8)
                val shaders = VideoShaders(InstrumentationRegistry.getInstrumentation().targetContext.assets, plan)
                shaders.capture(texture, matrix, false)
                shaders.render(false, true)
                val pixels = ByteBuffer.allocateDirect(plan.width * 4)
                GLES30.glReadPixels(0, plan.height / 2, plan.width, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
                GlUtil.checkGlError()
                fun sample(x: Int, c: Int) = pixels.get(x * 4 + c).toInt() and 255
                val edge = 68 * scale until (68 + levels.size) * scale
                val out = edge.map { sample(it, 1) }
                if (scale == 1) {
                    val gain = if (quality) 5 else 3
                    assertTrue("quality=$quality soft edge $out",
                        out[3] <= levels[3] - gain && out[4] >= levels[4] + gain)
                    val extra = if (quality) 4 else 0
                    assertEquals(listOf(130 + extra, 100 - extra, 200),
                        listOf(1, 4, 7).map { sample(48 + 8 + it, 1) })
                }
                assertTrue("quality=$quality overshoot $out", out.all { it in levels.first()..levels.last() })
                assertTrue("quality=$quality ringing $out", out.zipWithNext().all { (a, b) -> a <= b + 1 })
                for ((c, offset) in listOf(18, 0, -24).withIndex()) {
                    assertEquals(levels, levels.indices.map { sample((20 + it) * scale + scale / 2, c) - offset })
                    assertEquals(out, edge.map { sample(it, c) - offset })
                }
            }
        } finally {
            surface.release()
            source.release()
        }
    }

    // Replay the decoder's safe inset on a vertically padded external texture.
    // Single-pixel stripes reveal subpixel shifts even before upscaling.
    private fun verifyPaddedCapture() {
        val plan = EnhancementPlan(VideoInput(320, 180, 24f), 320, 180, false, false, false, 8)
        val shaders = VideoShaders(InstrumentationRegistry.getInstrumentation().targetContext.assets, plan)
        val texture = GlUtil.createExternalTexture()
        val source = SurfaceTexture(texture).apply { setDefaultBufferSize(320, 192) }
        val surface = Surface(source)
        try {
            val canvas = surface.lockCanvas(null)
            canvas.drawColor(Color.MAGENTA)
            val paint = Paint()
            for (y in 0 until 180) {
                paint.color = if (y % 2 == 0) Color.BLACK else Color.WHITE
                canvas.drawRect(0f, y.toFloat(), 320f, y + 1f, paint)
            }
            surface.unlockCanvasAndPost(canvas)
            source.updateTexImage()
            val matrix = FloatArray(16)
            source.getTransformMatrix(matrix)
            matrix[5] = -178f / 192
            matrix[13] = 179f / 192
            shaders.capture(texture, matrix, false)
            shaders.render(false, false)
            val pixels = ByteBuffer.allocateDirect(180 * 4)
            GLES30.glReadPixels(160, 0, 1, 180, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            GlUtil.checkGlError()
            for (y in 0 until 180) {
                val expected = if (y == 0 || y == 179) 128 else ((179 - y) % 2) * 255
                for (c in 0..2) {
                    val value = pixels.get(y * 4 + c).toInt() and 255
                    assertTrue("row $y channel $c was $value, expected $expected", abs(value - expected) <= 2)
                }
            }
        } finally {
            surface.release()
            source.release()
        }
    }

    // Both endpoints show grass at the true midpoint. A simple blend leaves
    // two faint outlines and a broken diagonal where the moving leg should be.
    private fun verifyCrossingAndFade(chip: String) {
        val plan = enhancementPlan(EnhancementSettings(interpolate = true), gpuProfile(chip),
            VideoInput(320, 180, 30f), 320, 180, 60f, 1f, false, false).plan!!
        val shaders = VideoShaders(InstrumentationRegistry.getInstrumentation().targetContext.assets, plan)
        val texture = GlUtil.createExternalTexture()
        val source = SurfaceTexture(texture).apply { setDefaultBufferSize(320, 180) }
        val surface = Surface(source)
        val paint = Paint().apply { color = Color.rgb(35, 32, 40) }
        val caption = Paint().apply { color = Color.WHITE }
        val matrix = FloatArray(16)
        val pixels = ByteBuffer.allocateDirect(320 * 180 * 4)
        fun center(y: Int) = 160 + (y - 90) / 3
        fun travel(y: Int) = 36 + y / 4
        fun green(x: Int, y: Int) = pixels.get(((179 - y) * 320 + x) * 4 + 1).toInt() and 255
        try {
            for (direction in listOf(-1, 1)) {
                for (sign in listOf(-direction, direction)) {
                    val canvas = surface.lockCanvas(null)
                    canvas.drawColor(Color.rgb(80, 130, 78))
                    for (y in 24 until 156) {
                        val x = center(y) + sign * travel(y)
                        canvas.drawRect(x - 13f, y.toFloat(), x + 14f, y + 1f, paint)
                    }
                    // A stationary subtitle stroke across both moving endpoints.
                    canvas.drawRect(32f, 150f, 288f, 153f, caption)
                    surface.unlockCanvasAndPost(canvas)
                    source.updateTexImage()
                    source.getTransformMatrix(matrix)
                    shaders.capture(texture, matrix, false)
                }
                shaders.render(true, false)
                pixels.clear()
                GLES30.glReadPixels(0, 0, 320, 180, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
                GlUtil.checkGlError()
                val rows = 32 until 148
                val solid = rows.count { green(center(it), it) < 80 }
                val clear = rows.count { y ->
                    green(center(y) - travel(y), y) >= 98 && green(center(y) + travel(y), y) >= 98
                }
                assertTrue("$chip broken midpoint ($solid solid rows)", solid >= 110)
                assertTrue("$chip duplicate edges ($clear clear rows)", clear >= 110)
                val ink = (150..152).minOf { y -> (32 until 288).minOf { x -> green(x, y) } }
                assertTrue("$chip damaged subtitle ($ink)", ink >= 252)
            }
            // A stationary pattern fades to half brightness. Matching the
            // dimming stripes to adjacent ones would move their boundaries.
            fun stripe(x: Int, y: Int) = if (((x - 100) / 6 + (y - 24) / 24) % 2 == 0) 208 else 144
            for (divisor in 1..2) {
                val canvas = surface.lockCanvas(null)
                canvas.drawColor(Color.rgb(60, 60, 60))
                for (y in 24 until 156 step 24) for (x in 100 until 220 step 6) {
                    val v = stripe(x, y) / divisor
                    paint.color = Color.rgb(v, v, v)
                    canvas.drawRect(x.toFloat(), y.toFloat(), x + 6f, minOf(y + 24, 156).toFloat(), paint)
                }
                surface.unlockCanvasAndPost(canvas)
                source.updateTexImage()
                source.getTransformMatrix(matrix)
                shaders.capture(texture, matrix, false)
            }
            shaders.render(true, false)
            pixels.clear()
            GLES30.glReadPixels(0, 0, 320, 180, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            GlUtil.checkGlError()
            val error = (32 until 148).sumOf { y ->
                (110 until 210).sumOf { x -> abs(green(x, y) - stripe(x, y) * 3 / 4) }
            }
            assertTrue("$chip distorted a stationary fade ($error)", error <= 116 * 100)
        } finally {
            surface.release()
            source.release()
        }
    }

    private fun verify(chip: String) {
        val plan = enhancementPlan(EnhancementSettings(true, true), gpuProfile(chip),
            VideoInput(128, 64, 25f), 256, 128, 60f, 1f, false, false).plan!!
        val shaders = VideoShaders(InstrumentationRegistry.getInstrumentation().targetContext.assets, plan)
        val texture = GlUtil.createExternalTexture()
        val source = SurfaceTexture(texture).apply { setDefaultBufferSize(128, 64) }
        val surface = Surface(source)
        val paint = Paint().apply { color = Color.WHITE }
        val matrix = FloatArray(16)
        fun capture(offset: Int?, background: Int = Color.BLACK, videoTransfer: Boolean = false) {
            val canvas = surface.lockCanvas(null)
            canvas.drawColor(background)
            if (offset != null) {
                // Identical halves for split comparison. Move two broad stripes
                // eight source pixels to the right between exposures.
                for (x in listOf(16, 80)) {
                    val left = x.toFloat() + offset
                    canvas.drawRect(left, 0f, left + 26, 64f, paint)
                }
            }
            surface.unlockCanvasAndPost(canvas)
            source.updateTexImage()
            source.getTransformMatrix(matrix)
            shaders.capture(texture, matrix, videoTransfer)
        }
        fun scan(mid: Boolean, compare: Boolean = false): List<Int> {
            shaders.render(mid, compare)
            val rgba = ByteBuffer.allocateDirect(256 * 4)
            GLES30.glReadPixels(0, 64, 256, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, rgba)
            GlUtil.checkGlError()
            return List(256) { rgba.get(it * 4).toInt() and 255 }
        }
        try {
            capture(0)
            val split = scan(false, true)
            assertTrue("$chip missing stripe", split[42] > 245 && split[12] < 10)
            assertTrue("$chip filter identical to bilinear ${split.subList(29,36)} ${split.subList(157,164)}",
                (29..35).any { abs(split[it] - split[it + 128]) > 2 })
            // Vary the edge's position relative to the motion grid. A half-
            // strength blend can cross 50% at the right spot but leave a halo.
            for (start in 0..7) {
                if (start != 0) capture(start)
                capture(start + 8)
                val mid = scan(true)
                val original = scan(false)
                val x = 40 + 2 * start
                val dim = mid.indexOfFirst { it >= 75 }
                val bright = mid.indexOfFirst { it >= 180 }
                assertTrue("$chip expected a sharp edge at $x, got $dim..$bright",
                    dim in x - 3..x + 2 && bright in x - 2..x + 3 && bright - dim <= 3)
                assertTrue("$chip midpoint is a blend or duplicate", mid[x - 5] < 65 && mid[x + 4] > 190)
                assertTrue("$chip lost original frame", original[x + 4] < 10 && original[x + 14] > 245)
            }
            capture(null)
            capture(null, Color.WHITE)
            assertTrue("$chip blended across a scene cut", scan(true).all { it < 5 })
            assertTrue("$chip failed to show next scene", scan(false).all { it > 250 })
            val dark = Color.rgb(32, 32, 32)
            capture(null, dark)
            assertTrue("$chip changed sRGB", scan(false)[60] in 31..33)
            capture(null, dark, videoTransfer = true)
            assertTrue("$chip lost SDR shadow detail", scan(false)[60] in 47..49)
            val grey = Color.rgb(102, 102, 102)
            for (preserve in listOf(true, false)) {
                val convert = needsSrgbConversion(0x104, true, preserve)
                repeat(2) { capture(null, grey, videoTransfer = convert) }
                val expected = if (preserve) 102 else 116
                for (midpoint in listOf(false, true)) {
                    assertTrue("$chip grey changed on midpoint=$midpoint preserve=$preserve",
                        scan(midpoint).all { abs(it - expected) <= 1 })
                }
            }
        } finally {
            surface.release()
            source.release()
        }
    }
}
