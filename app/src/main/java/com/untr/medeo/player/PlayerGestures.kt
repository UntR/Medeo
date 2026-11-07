package com.untr.medeo.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun seekPreviewPosition(origin: Long, deltaX: Float, width: Int, duration: Long): Long =
    (origin + (deltaX / width.coerceAtLeast(1) * 120_000L).toLong()).coerceIn(0, duration.coerceAtLeast(0))

internal fun Modifier.playerGestures(
    player: Player,
    controlsLocked: Boolean,
    onToggleControls: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPreviewSeek: (Long?) -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onLongPressBoost: (Boolean, Float) -> Unit
): Modifier = pointerInput(controlsLocked, player) {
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
                val origin = player.currentPosition.coerceAtLeast(0)
                val duration = player.duration.coerceAtLeast(0)
                var total = Offset.Zero
                var mode: GestureMode? = null
                var boosting = false
                var cancelled = false
                var preview: Long? = null
                val hold = if (!controlsLocked) launch {
                    delay(viewConfiguration.longPressTimeoutMillis)
                    if (mode == null && total.getDistance() < slop) {
                        pendingTap?.cancel()
                        lastTapTime = -1
                        boosting = true
                        onLongPressBoost(true, originalSpeed)
                    }
                } else null
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || event.changes.count { it.pressed } > 1 || change.isConsumed) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            cancelled = change.position.x !in 0f..size.width.toFloat() ||
                                change.position.y !in 0f..size.height.toFloat()
                            break
                        }
                        val delta = change.position - change.previousPosition
                        total += delta
                        if (mode == null && !boosting && !controlsLocked && total.getDistance() > slop) {
                            mode = when {
                                abs(total.x) > abs(total.y) * 1.2f -> GestureMode.Seek
                                abs(total.y) > abs(total.x) * 1.2f ->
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
                    if (!cancelled && mode == GestureMode.Seek) preview?.let(onSeekTo)
                    if (!cancelled && mode == null && !boosting && total.getDistance() <= slop) {
                        val now = down.uptimeMillis
                        val doubleTap = lastTapTime >= 0 && now - lastTapTime <= doubleTapTimeout &&
                            (start - lastTapPosition).getDistance() < 96.dp.toPx()
                        if (doubleTap) {
                            pendingTap?.cancel()
                            lastTapTime = -1
                            if (controlsLocked) onToggleControls() else onTogglePlay()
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
                    if (boosting) onLongPressBoost(false, originalSpeed)
                }
            }
        } finally {
            pendingTap?.cancel()
        }
    }
}

private enum class GestureMode { Seek, Brightness, Volume }
