package com.untr.medeo.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackMonitorTest {
    @Test fun rateUsesElapsedTimeAndDoesNotInventMissingSamples() {
        assertEquals("--", transferRate(1024, 0))
        assertEquals("--", transferRate(-1, 1000))
        assertEquals("0 KB/s", transferRate(0, 1000))
        assertEquals("512 KB/s", transferRate(1024 * 1024, 2000))
        assertEquals("2.50 MB/s", transferRate(1280 * 1024, 500))
    }
}
