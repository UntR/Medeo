package com.untr.medeo.player

import org.junit.Assert.*
import org.junit.Test

class EnhancementPolicyTest {
    private val movie = VideoInput(960, 540, 24f)
    private val both = EnhancementSettings(upscale = true, interpolate = true)

    private fun decide(
        soc: String = "SM8450", options: EnhancementSettings = both,
        input: VideoInput = movie, speed: Float = 1f, pip: Boolean = false, hot: Boolean = false,
        refresh: Float = 60f, width: Int = 1920, height: Int = 1080
    ) = enhancementPlan(options, gpuProfile(soc), input, width, height, refresh, speed, pip, hot).plan

    @Test fun defaultAndIneligibleInputsStayDirect() {
        assertNull(decide(options = EnhancementSettings()))
        assertNull(decide(speed = 0.75f))
        assertNull(decide(speed = 2f))
        assertNull(decide(pip = true))
        assertNull(decide(hot = true))
        assertNull(decide(input = movie.copy(bypassReason = "HDR")))
        assertNull(decide(input = VideoInput(3840, 2160, 30f)))
        assertNull(decide(input = movie.copy(width = -1)))
        assertNull(decide(width = 0))
    }

    @Test fun profileSelectsBothFamiliesAndOffersExplicitOverride() {
        assertEquals(8, decide("Qualcomm SM8450-AB")!!.block)
        assertEquals(10, decide("MediaTek mt6983")!!.block)
        assertFalse(decide("MT6983")!!.quality)
        assertFalse(decide("Snapdragon 8 Gen 1")!!.quality)
        assertTrue(decide("SM8750")!!.quality)
        assertEquals(6, decide("Snapdragon SM8850")!!.block)
        assertTrue(decide("Snapdragon 8Gen5")!!.quality)
        assertTrue(decide("Qualcomm Snapdragon 8 Gen 6")!!.quality)
        assertTrue(decide("MediaTek Dimensity9400")!!.quality)
        assertEquals(8, decide("Dimensity 9400")!!.block)
        assertTrue(decide("MT6993")!!.quality)
        assertFalse(decide("ranchu")!!.quality)
        assertTrue(decide("ranchu", both.copy(level = EnhancementLevel.Quality))!!.quality)
        assertFalse(decide("SM8850", both.copy(level = EnhancementLevel.Fast))!!.quality)
    }

    @Test fun avoidUpscalingWhenScreenOrBudgetIsSmallerThanSource() {
        val hd = VideoInput(1920, 1080, 25f)
        val motion = decide(input = hd, width = 1080, height = 608)!!
        assertFalse(motion.upscale)
        assertTrue(motion.interpolate)
        assertEquals(1920, motion.width)
        assertNull(decide(options = both.copy(interpolate = false), input = hd, width = 1919))
        assertNull(decide(options = both.copy(interpolate = false), input = hd, height = 1079))
        assertEquals(1080, decide(width = 2560, height = 1440)!!.height)
        assertEquals(1440, decide("SM8850", width = 2560, height = 1440)!!.height)
    }

    @Test fun sourceSizeRetainsDetailRestorationEvenAtTheEfficiencyLimit() {
        val hd = VideoInput(1920, 1080, 25f)
        for (options in listOf(both, both.copy(interpolate = false))) {
            val native = decide(options = options, input = hd)!!
            assertTrue(native.upscale)
            assertEquals(options.interpolate, native.interpolate)
            assertEquals(native, decide(options = options, input = hd, width = 2560, height = 1440))
        }
        assertFalse(decide(options = both.copy(upscale = false), input = hd)!!.upscale)
    }

    @Test fun onlyDoubleFilmAndTvCadencesWithoutDisablingIndependentUpscaling() {
        for (fps in listOf(23.976f, 24f, 25f, 29.97f, 30f)) {
            assertTrue(decide(input = movie.copy(fps = fps), refresh = 59.94f)!!.interpolate)
        }
        for (fps in listOf(-1f, 0f, 15f, 27f, 50f, 60f)) {
            val plan = decide(input = movie.copy(fps = fps))!!
            assertFalse(plan.interpolate)
            assertTrue(plan.upscale)
        }
        assertNull(decide(options = both.copy(upscale = false), refresh = 30f))
    }

    @Test fun overloadReducesCostAndEndsAtDirectVideo() {
        val fast = decide("SM8850")!!.reduce(both)
        assertEquals(EnhancementLevel.Fast, fast.level)
        val single = decide("SM8850", fast)!!.reduce(fast)
        assertTrue(single.upscale)
        assertFalse(single.interpolate)
        assertFalse(decide(options = single)!!.reduce(single).enabled)
    }

    @Test fun hlsWithNoMetadataUsesStablePtsIncludingFractionalRates() {
        val source = SourceCadence()
        assertNull(source.sample(100))
        assertNull(source.sample(480_000))
        for (i in 1..7) assertNull(source.sample(480_000 + i * 41_708L))
        assertEquals(23.976f, source.sample(480_000 + 8 * 41_708L)!!, 0.01f)
    }

    @Test fun interpolationUsesPresentationTimeAndNeverCrossesGapsOrSeeks() {
        val clock = FrameClock(25f)
        assertNull(clock.next(0, 1_000_000_000))
        assertEquals(1_020_000_000L, clock.next(40_000, 1_033_333_333))
        assertEquals(1_040_000_000L, clock.targetNs)
        assertNull(clock.next(120_000, 1_120_000_000))
        assertNull(clock.next(120_000, 1_160_000_000))
        assertNull(clock.next(0, 1_200_000_000))
        clock.reset()
        assertNull(clock.next(40_000, 1_240_000_000))
        assertNull(clock.next(80_000, 1_400_000_000))
    }
}
