package com.untr.medeo.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.untr.medeo.data.local.PlayerPreferences
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun seekPreviewPosition(origin: Long, deltaX: Float, width: Int, duration: Long): Long =
    (origin + (deltaX / width.coerceAtLeast(1) * 120_000L).toLong()).coerceIn(0, duration.coerceAtLeast(0))

internal enum class BoostAction { Hold, LockReady, ResetReady, Lock, Reset, Restore }

internal fun Modifier.playerGestures(
    player: Player,
    controlsLocked: Boolean,
    onToggleControls: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPreviewSeek: (Long?) -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onLongPressBoost: (BoostAction, Float) -> Unit,
    portrait: Boolean,
    boostLocked: Boolean,
    onZoom: (Float) -> Unit = {},
    onSkip: (Int) -> Unit = {},
    itemKey: Int = 0,
    preferences: PlayerPreferences = PlayerPreferences()
): Modifier = pointerInput(controlsLocked, player, itemKey, preferences, portrait, boostLocked) {
    coroutineScope {
        var pendingTap: Job? = null
        var lastTapTime = -1L
        var lastTapPosition = Offset.Zero
        val slop = viewConfiguration.touchSlop
        val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
        try {
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = down.position
                val originalSpeed = player.playbackParameters.speed
                val holdSpeed = if (portrait && boostLocked) originalSpeed else preferences.boost
                val origin = player.currentPosition.coerceAtLeast(0)
                val duration = player.duration.coerceAtLeast(0)
                var total = Offset.Zero
                var mode: GestureMode? = null
                var boosting = false
                var boostAction = BoostAction.Hold
                var cancelled = false
                var preview: Long? = null
                val hold = if (!controlsLocked) launch {
                    delay(viewConfiguration.longPressTimeoutMillis)
                    if (mode == null && total.getDistance() < slop) {
                        pendingTap?.cancel()
                        lastTapTime = -1
                        boosting = true
                        onLongPressBoost(BoostAction.Hold, holdSpeed)
                    }
                } else null
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (event.changes.count { it.pressed } >= 2) {
                            hold?.cancel()
                            pendingTap?.cancel()
                            lastTapTime = -1
                            cancelled = true
                            onPreviewSeek(null)
                            if (boosting) {
                                boosting = false
                                onLongPressBoost(BoostAction.Restore, originalSpeed)
                            }
                            if (!controlsLocked && preferences.pinch) onZoom(event.calculateZoom())
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        if (cancelled || change == null || change.isConsumed) {
                            cancelled = true
                            break
                        }
                        if (boosting && portrait) {
                            val drag = change.position - start
                            val vertical = abs(drag.y) > maxOf(abs(drag.x), 16.dp.toPx())
                            val next = when {
                                !vertical -> BoostAction.Hold
                                boostLocked && drag.y < 0 && change.position.y <= 32.dp.toPx() ->
                                    BoostAction.ResetReady
                                !boostLocked && drag.y > 0 &&
                                    (drag.y >= 48.dp.toPx() || change.position.y >= size.height - 16.dp.toPx()) ->
                                    BoostAction.LockReady
                                else -> BoostAction.Hold
                            }
                            if (boostAction != next) {
                                boostAction = next
                                onLongPressBoost(next, holdSpeed)
                            }
                        }
                        if (!change.pressed) {
                            cancelled = change.position.x !in 0f..size.width.toFloat() ||
                                (boostAction == BoostAction.Hold && change.position.y !in 0f..size.height.toFloat())
                            break
                        }
                        val delta = change.position - change.previousPosition
                        total += delta
                        if (mode == null && !boosting && !controlsLocked && total.getDistance() > slop) {
                            mode = when {
                                preferences.swipeSeek && abs(total.x) > abs(total.y) * 1.2f -> GestureMode.Seek
                                preferences.verticalGestures && abs(total.y) > abs(total.x) * 1.2f ->
                                    if (start.x < size.width / 2f) GestureMode.Brightness else GestureMode.Volume
                                else -> null
                            }
                            if (mode != null) {
                                hold?.cancel()
                                pendingTap?.cancel()
                                lastTapTime = -1
                            }
                        }
                        when (mode) {
                            GestureMode.Seek -> if (duration > 0 && player.isCurrentMediaItemSeekable) {
                                preview = seekPreviewPosition(origin, total.x, size.width, duration)
                                onPreviewSeek(preview)
                                change.consume()
                            }
                            GestureMode.Brightness -> {
                                onBrightnessDelta((-delta.y / size.height).coerceIn(-0.08f, 0.08f))
                                change.consume()
                            }
                            GestureMode.Volume -> {
                                onVolumeDelta((-delta.y / size.height).coerceIn(-0.08f, 0.08f))
                                change.consume()
                            }
                            null -> if (boosting) change.consume()
                        }
                    }
                    if (!cancelled && boosting && boostAction != BoostAction.Hold) {
                        if (boostAction == BoostAction.LockReady) onLongPressBoost(BoostAction.Lock, holdSpeed)
                        else onLongPressBoost(BoostAction.Reset, 1f)
                        boosting = false
                        return@awaitEachGesture
                    }
                    if (!cancelled && mode == GestureMode.Seek) preview?.let(onSeekTo)
                    if (!cancelled && mode == null && !boosting && total.getDistance() <= slop) {
                        val now = down.uptimeMillis
                        val doubleTap = lastTapTime >= 0 && now - lastTapTime <= doubleTapTimeout &&
                            (start - lastTapPosition).getDistance() < 96.dp.toPx()
                        if (doubleTap) {
                            pendingTap?.cancel()
                            lastTapTime = -1
                            val jump = when {
                                start.x < size.width / 3f -> -preferences.doubleTapSeconds
                                start.x > size.width * 2f / 3f -> preferences.doubleTapSeconds
                                else -> 0
                            }
                            when {
                                controlsLocked -> onToggleControls()
                                jump == 0 -> onTogglePlay()
                                duration > 0 && player.isCurrentMediaItemSeekable -> {
                                    onSeekTo((origin + jump * 1000L).coerceIn(0, duration))
                                    onSkip(jump)
                                }
                            }
                        } else {
                            lastTapTime = now
                            lastTapPosition = start
                            pendingTap?.cancel()
                            pendingTap = launch {
                                delay(doubleTapTimeout)
                                onToggleControls()
                            }
                        }
                    }
                } finally {
                    hold?.cancel()
                    onPreviewSeek(null)
                    if (boosting) onLongPressBoost(BoostAction.Restore, originalSpeed)
                }
            }
        } finally {
            pendingTap?.cancel()
        }
    }
}

private enum class GestureMode { Seek, Brightness, Volume }
