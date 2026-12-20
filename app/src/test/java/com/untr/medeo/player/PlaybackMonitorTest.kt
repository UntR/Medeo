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

    @Test fun cacheShareUsesBytesAndHandlesNoTransfers() {
        assertEquals("--", cacheShare(0, 0))
        assertEquals("25%", cacheShare(1024, 3072))
        assertEquals("100%", cacheShare(1024, 0))
    }

    @Test fun preloadRequiresWifiAndEnoughPlaybackTimeAtCurrentSpeed() {
        assertEquals(false, canPreloadNext(31_000, 30_000, 1f, true))
        assertEquals(false, canPreloadNext(30_000, 30_000, 1f, false))
        assertEquals(false, canPreloadNext(30_000, 8_000, 3f, true))
        assertEquals(true, canPreloadNext(30_000, 24_000, 3f, true))
        assertEquals(true, canPreloadNext(2_000, 2_000, 3f, true))
        assertEquals(false, canPreloadNext(0, 0, 1f, true))
    }
}
