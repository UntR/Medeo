package com.untr.medeo.player

import com.untr.medeo.data.local.LineSample
import com.untr.medeo.data.local.SkipTimes
import com.untr.medeo.data.local.lineScore
import com.untr.medeo.data.model.Episode
import com.untr.medeo.data.model.PlaySource
import com.untr.medeo.data.model.VodDetail
import com.untr.medeo.data.model.VodItem
import org.junit.Assert.*
import org.junit.Test

class PlaybackPolicyTest {
    @Test fun routeScoresNeedEnoughObservations() {
        val good = LineSample(true, 500, 0)
        val slow = LineSample(true, 5000, 3)
        assertNull(listOf(good, good).lineScore())
        assertTrue(List(4) { good }.lineScore()!! > List(4) { slow }.lineScore()!!)
        assertEquals(0, List(5) { LineSample(false, null, 0) }.lineScore())
    }

    @Test fun switchSkipsTriedUnmatchedAndAmbiguousEpisodes() {
        val item = VodItem("a", "a", 1L, "剧", null, "2026", null, null, null)
        val target = "2026-12-19 特辑"
        val names = listOf(listOf(target), listOf("2026-12-18"), listOf(target, target), listOf(target), listOf(target))
        val lines = names.mapIndexed { i, list -> PlaySource("L$i", list.map { Episode(it, "url") }) }
        val state = PlayerUiState(details = listOf(VodDetail(item, null, null, null, lines)))
        val routes = lines.indices.map { PlayerRoute(0, it, "L$it", "L$it", 100 - it, 5) }
        assertEquals(3, bestRoute(routes, state, target, setOf(0 to 0))?.line)
        assertNull(bestRoute(routes, state, target, setOf(0 to 0, 0 to 3, 0 to 4)))
    }

    @Test fun timerAndSkipRespectShortVideosAndDeadlines() {
        assertEquals(90_000L, endPosition(100_000, SkipTimes(20, 10)))
        assertEquals(20_000L, endPosition(20_000, SkipTimes(20, 10)))
        assertFalse(SleepTimer().expired(3000))
        assertTrue(SleepTimer(deadline = 3000).expired(3000))
        assertEquals(SleepTimer(episodes = 1), SleepTimer(episodes = 2).afterEpisode())
        assertEquals(SleepTimer(), SleepTimer(episodes = 1).afterEpisode())
    }
}
