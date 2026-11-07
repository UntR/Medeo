package com.untr.medeo.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerGesturesTest {
    @Test fun seekPreviewClampsBothEndsAndIgnoresMissingDuration() {
        assertEquals(120_000L, seekPreviewPosition(60_000, 150f, 300, 300_000))
        assertEquals(0L, seekPreviewPosition(60_000, -600f, 300, 300_000))
        assertEquals(300_000L, seekPreviewPosition(260_000, 300f, 300, 300_000))
        assertEquals(0L, seekPreviewPosition(60_000, 150f, 300, 0))
    }
}
