package com.untr.medeo.ui.settings

import com.untr.medeo.data.local.SourceHealthStatus.AVAILABLE
import com.untr.medeo.data.local.SourceHealthStatus.UNAVAILABLE
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleBatchTest {
    private val enabled = setOf("old", "unrelated")

    @Test fun partialAndOfflineBatchesNeverChangeSwitches() {
        val partial = RuleBatch(3, mapOf("old" to UNAVAILABLE, "new" to AVAILABLE))
        val offline = RuleBatch(1, mapOf("old" to UNAVAILABLE))
        for (batch in listOf(partial, offline)) {
            assertEquals(enabled, batch.target(enabled, false))
            assertEquals(enabled, batch.target(enabled, true))
        }
    }

    @Test fun onlyFullApplyEnablesPreviouslyDisabledRules() {
        val batch = RuleBatch(2, mapOf("old" to UNAVAILABLE, "new" to AVAILABLE))
        assertEquals(setOf("unrelated"), batch.target(enabled, true))
        assertEquals(setOf("new", "unrelated"), batch.target(enabled, false))
        assertEquals(setOf("old"), batch.failed)
    }

    @Test fun concurrentChecksAreBounded() = runBlocking {
        var active = 0
        var peak = 0
        var finished = 0
        testInBatches((1..30).toList()) {
            active++
            peak = maxOf(peak, active)
            delay(5)
            active--
            finished++
        }
        assertEquals(6, peak)
        assertEquals(30, finished)
    }
}
