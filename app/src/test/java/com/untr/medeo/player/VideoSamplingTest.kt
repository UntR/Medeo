package com.untr.medeo.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSamplingTest {
    private val matrix = FloatArray(16)
    private val bounds = FloatArray(4)

    private fun source(sy: Float, ty: Float, sx: Float = 1f, tx: Float = 0f) = floatArrayOf(
        sx, 0f, 0f, 0f, 0f, sy, 0f, 0f, 0f, 0f, 1f, 0f, tx, ty, 0f, 1f
    )

    @Test fun decoderCropsRestoreCentersAndProtectBothEdges() {
        // Vertical SurfaceTexture coefficients as delivered by the decoder.
        for ((size, buffer, input) in listOf(
            Triple(360, 368, source(-0.97282606f, 0.9755435f)),
            Triple(540, 544, source(-0.9889706f, 0.99080884f)),
            Triple(1080, 1088, source(-0.99080884f, 0.99172795f))
        )) {
            val original = input.copyOf()
            alignCapture(640, size, input, matrix, bounds)
            assertArrayEquals(original, input, 0f)
            checkAxis(1, size, buffer, true)
            checkAxis(0, 640, 640, false)
        }
    }

    @Test fun croppedAxesAreIndependentAndRetainMirroring() {
        for (mirror in listOf(false, true)) {
            val sx = (if (mirror) -852f else 852f) / 864f
            val tx = (if (mirror) 853f else 1f) / 864f
            alignCapture(854, 540, source(538f / 544, 1f / 544, sx, tx), matrix, bounds)
            checkAxis(0, 854, 864, mirror)
            checkAxis(1, 540, 544, false)
        }
    }

    private fun checkAxis(axis: Int, size: Int, buffer: Int, mirror: Boolean) {
        val inset = if (size == buffer) 0f else 1f
        assertEquals(inset, bounds[axis] * buffer, 0.001f)
        assertEquals(size - inset, bounds[axis + 2] * buffer, 0.001f)
        for (i in 0 until size) {
            val uv = (i + 0.5f) / size
            val coord = matrix[axis * 5] * uv + matrix[12 + axis]
            val actual = coord.coerceIn(bounds[axis], bounds[axis + 2]) * buffer
            val center = if (mirror) size - i - 0.5f else i + 0.5f
            assertEquals("size=$size i=$i", center.coerceIn(inset, size - inset), actual, 0.001f)
        }
    }

    @Test fun unrecognizedTransformsResetPreviouslyCroppedBounds() {
        val crop = source(-538f / 544, 539f / 544)
        alignCapture(960, 540, crop, matrix, bounds)
        for (input in listOf(
            source(-1f, 1f),
            source(-540f / 544, 540f / 544), // no safety inset
            source(-538f / 544, 540f / 544), // offset crop
            source(-539f / 544, 539.5f / 544), // half-texel RGB inset
            source(-538f / 540, 539f / 540), // no padding
            source(-538f / 544.25f, 539f / 544.25f),
            source(0f, 0f), source(Float.NaN, 0f), source(Float.NEGATIVE_INFINITY, 0f),
            source(crop[5], Float.NaN), source(crop[5], Float.POSITIVE_INFINITY),
            crop.copyOf().apply { this[1] = 0.1f },
            crop.copyOf().apply { this[4] = -0.1f },
            source(0f, 1f, 0f).apply { this[1] = -1f; this[4] = 1f }
        )) {
            alignCapture(960, 540, input, matrix, bounds)
            assertArrayEquals(input, matrix, 0f)
            assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), bounds, 0f)
        }
    }
}
