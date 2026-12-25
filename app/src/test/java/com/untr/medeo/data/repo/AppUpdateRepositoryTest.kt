package com.untr.medeo.data.repo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateRepositoryTest {
    @Test fun comparesVersionSegmentsNumerically() {
        assertTrue(isNewerStableRelease("v0.2.6", "v0.2.6.1"))
        assertFalse(isNewerStableRelease("v0.2.6.1", "v0.2.6"))
        assertTrue(isNewerStableRelease("v0.2.6.1", "v0.2.7"))
        assertTrue(isNewerStableRelease("v0.1.9", "v0.1.10"))
        assertTrue(isNewerStableRelease("v0.9.9", "1.0.0"))
        assertFalse(isNewerStableRelease("v1.2.0", "v1.1.99"))
        assertFalse(isNewerStableRelease("v1.2", "v1.2.0"))
        assertFalse(isNewerStableRelease("v0.1.8", "v0.1.8"))
    }

    @Test fun stableReleaseSupersedesSamePrerelease() {
        assertTrue(isNewerStableRelease("v1.2.0-beta.1", "v1.2.0"))
        assertFalse(isNewerStableRelease("v1.2.0+local", "v1.2.0"))
        assertThrows(IllegalArgumentException::class.java) { isNewerStableRelease("v0.1.8", "latest") }
    }
}
