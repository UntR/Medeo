package com.untr.medeo.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.untr.medeo.data.local.SkipTimes
import com.untr.medeo.data.model.matchingEpisodeIndex

internal data class PlayerRoute(
    val detail: Int, val line: Int, val key: String, val label: String, val score: Int?, val samples: Int
)

internal fun bestRoute(
    routes: List<PlayerRoute>,
    state: PlayerUiState,
    episode: String,
    tried: Set<Pair<Int, Int>>
): PlayerRoute? = routes.filter { route ->
    (route.detail to route.line) !in tried &&
        state.playSource(route.detail, route.line)?.let { matchingEpisodeIndex(it.episodes, episode) } != null
}.maxByOrNull { it.score ?: 50 }

internal data class SleepTimer(val deadline: Long = 0, val episodes: Int = 0) {
    fun expired(now: Long) = deadline > 0 && now >= deadline
    fun afterEpisode() = if (episodes > 0) copy(episodes = episodes - 1) else this
}

internal class PlaybackControls {
    var tools by mutableStateOf(false)
    var timer by mutableStateOf(SleepTimer())
    var audioDelayMs by mutableStateOf(0)
    var quality by mutableStateOf<Int?>(null)
    var notice by mutableStateOf<String?>(null)
    var prompt by mutableStateOf(false)
    var countdown by mutableStateOf<Int?>(null)
    val tried = mutableSetOf<Pair<Int, Int>>()
}

internal fun endPosition(duration: Long, skip: SkipTimes): Long =
    if (duration > (skip.intro + skip.outro) * 1000L) duration - skip.outro * 1000L else duration
