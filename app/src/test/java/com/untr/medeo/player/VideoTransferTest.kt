package com.untr.medeo.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoTransferTest {
    @Test fun onlyMeasuredCompositorKeepsLegacyVideoLevels() {
        assertTrue(preservesLegacySdr("OnePlus", "PLK110", 37))
        assertFalse(preservesLegacySdr("OnePlus", "PLK110", 36))
        assertFalse(preservesLegacySdr("OnePlus", "PLK110", 38))
        assertFalse(preservesLegacySdr("OnePlus", "other", 37))
        assertFalse(preservesLegacySdr("other", "PLK110", 37))
    }

    @Test fun legacyTagsOverrideFormatAndUnknownFramesUseFormat() {
        for (preserve in listOf(true, false)) for (fallback in listOf(true, false)) {
            for (space in 0x101..0x104) {
                assertEquals(!preserve, needsSrgbConversion(space, fallback, preserve))
            }
            assertEquals(fallback, needsSrgbConversion(0, fallback, preserve))
        }
    }
}
