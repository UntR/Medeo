package com.untr.medeo.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.untr.medeo.ui.components.MedeoTextButton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private val speedOptions = listOf(0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f, 3f)
private val cycle = 2f * PI.toFloat()

// 微调值在相邻两档之间按比例显示，预设本身等距排列。
private fun speedPosition(speed: Float): Float {
    val lower = speedOptions.indexOfLast { it <= speed }
    if (lower < 0) return 0f
    if (lower == speedOptions.lastIndex) return lower.toFloat()
    return lower + (speed - speedOptions[lower]) / (speedOptions[lower + 1] - speedOptions[lower])
}

@Composable
internal fun SpeedSlider(
    speed: Float,
    onSelect: (Float) -> Unit,
    modifier: Modifier = Modifier,
    fineTune: Boolean = false
) {
    var draft by remember(speed) { mutableStateOf<Float?>(null) }
    val select by rememberUpdatedState(onSelect)
    val shown = draft ?: speed
    val readout = formatSpeed(shown).replace('x', '×')
    val position = speedPosition(shown)
    val last = speedOptions.lastIndex
    val colors = MaterialTheme.colorScheme
    val phase = if (shown == 3f) {
        rememberInfiniteTransition(label = "火光").animateFloat(
            0f, cycle, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "火焰与火星"
        )
    } else null
    val accent = if (phase != null) Color(0xFFFF802B) else if (fineTune) colors.primary else Color(0xFF91C4FF)

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (fineTune) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                MedeoTextButton(
                    onClick = { onSelect((floor(speed * 10) + 1) / 10f) },
                    enabled = speed < 3f,
                    modifier = Modifier.semantics { contentDescription = "提高倍速" }
                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                Text(readout, Modifier.padding(vertical = 8.dp), color = accent, style = MaterialTheme.typography.headlineMedium)
                MedeoTextButton(
                    onClick = { onSelect((ceil(speed * 10) - 1) / 10f) },
                    enabled = speed > .5f,
                    modifier = Modifier.semantics { contentDescription = "降低倍速" }
                ) { Text("−", style = MaterialTheme.typography.titleLarge) }
            }
        }

        BoxWithConstraints(Modifier.height(292.dp)) {
            val inset = (maxHeight * .12f).coerceAtMost(32.dp)
            val step = (maxHeight - inset * 2) / last
            val font = with(LocalDensity.current) { minOf(15.sp.toDp(), step * .72f, 19.dp) }
            val background = if (fineTune) colors.background else Color(0xD9171921)
            val ink = if (fineTune) colors.onSurfaceVariant else Color.White.copy(alpha = .8f)

            Box(
                Modifier.width(50.dp + font * 3).height(maxHeight)
                    .background(background, RoundedCornerShape(24.dp))
                    .clearAndSetSemantics {
                        contentDescription = "播放倍速"
                        stateDescription = readout
                        progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..last.toFloat(), last - 1)
                        setProgress {
                            val next = speedOptions[it.roundToInt().coerceIn(0, last)]
                            if (next != speed) onSelect(next)
                            next != speed
                        }
                    }
                    .onKeyEvent {
                        if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val next = when (it.key) {
                            Key.DirectionUp -> speedOptions.indexOfFirst { it > shown }
                            Key.DirectionDown -> speedOptions.indexOfLast { it < shown }
                            else -> return@onKeyEvent false
                        }
                        speedOptions.getOrNull(next)?.let(onSelect)
                        true
                    }
                    .focusable()
                    .pointerInput(inset, speed) {
                        val edge = inset.toPx()
                        fun speedAt(y: Float): Float {
                            val fraction = (size.height - edge - y) / (size.height - 2 * edge)
                            return speedOptions[(fraction.coerceIn(0f, 1f) * last).roundToInt()]
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            try {
                                draft = speedAt(down.position.y)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.singleOrNull() ?: break
                                    if (change.isConsumed || change.id != down.id) break
                                    draft = speedAt(change.position.y)
                                    change.consume()
                                    if (!change.pressed) {
                                        draft?.let(select)
                                        break
                                    }
                                }
                            } finally {
                                draft = null
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = size.width - 22.dp.toPx()
                    val start = Offset(x, size.height - inset.toPx())
                    val end = Offset(x, inset.toPx())
                    val thumb = Offset(x, start.y - step.toPx() * position)
                    val radius = minOf(14.dp.toPx(), inset.toPx() * .51f)
                    val width = radius * 1.08f
                    if (phase != null) {
                        drawFireTrack(phase.value, start, end, width)
                        drawFlames(phase.value, thumb, radius)
                    } else {
                        drawLine(ink.copy(alpha = .22f), start, end, width, StrokeCap.Round)
                        drawLine(Color(0xFF3482FF), start, thumb, width, StrokeCap.Round)
                        for (i in 0..last * 2) {
                            val y = start.y - step.toPx() * i / 2
                            val mark = if (i < position * 2) Color.White else ink
                            if (i % 2 == 0) drawCircle(mark, 1.8.dp.toPx(), Offset(x, y))
                            else drawLine(mark.copy(alpha = .45f), Offset(x - width * .18f, y),
                                Offset(x + width * .18f, y), 1.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    drawCircle(Color.Black.copy(alpha = .15f), radius + 1.dp.toPx(), thumb + Offset(0f, 1.dp.toPx()))
                    drawCircle(Color.White, radius, thumb)
                    val grip = Offset(radius * .4f, 0f)
                    drawLine(if (phase == null) Color(0xFF3482FF) else Color(0xFFED551C),
                        thumb - grip, thumb + grip, 2.5.dp.toPx(), StrokeCap.Round)
                }
                speedOptions.forEachIndexed { i, option ->
                    val active = if (fineTune) option == shown else i == position.roundToInt()
                    if (!fineTune && !active && abs(i - position) < .75f) return@forEachIndexed
                    val slot = if (active) position else i.toFloat()
                    val labelSize = with(LocalDensity.current) { (if (active) font else font * .8f).toSp() }
                    Text(
                        if (active && !fineTune) readout else formatSpeed(option).removeSuffix("x"),
                        Modifier.align(Alignment.CenterEnd).padding(end = 43.dp).offset(y = step * (last / 2f - slot)),
                        color = if (active) accent else ink,
                        fontSize = labelSize, lineHeight = labelSize * 1.1f, maxLines = 1,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFireTrack(t: Float, start: Offset, end: Offset, width: Float) {
    val peak = .5f + .25f * sin(t)
    val light = Brush.verticalGradient(
        0f to Color(0xFFFF4213), peak * .6f to Color(0xFFFF8526),
        peak to Color(0xFFFFDA79), peak + (1f - peak) * .55f to Color(0xFFFF8020),
        1f to Color(0xFFE83819), startY = end.y, endY = start.y
    )
    drawLine(light, start, end, width, StrokeCap.Round)
    repeat(16) { i ->
        val rise = (t / cycle * 2 + i * .37f) % 1f
        val x = start.x + width * .32f * sin(t + i)
        val y = start.y - (start.y - end.y) * rise
        drawCircle(Color.White.copy(alpha = .9f * sin(PI.toFloat() * rise)),
            (1f + i % 3 * .32f).dp.toPx(), Offset(x, y))
    }
}

private fun DrawScope.drawFlames(t: Float, thumb: Offset, radius: Float) {
    val glow = radius * 2.1f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF7B15), Color.Transparent), thumb, glow), glow, thumb)
    drawCircle(Color(0xFFFFA831), radius * 1.15f, thumb)
    val fire = Brush.verticalGradient(listOf(Color(0xFFFF3E19), Color(0xFFFFA831)), thumb.y - glow, thumb.y)
    repeat(5) { i ->
        val x = thumb.x + (i - 2) * radius / 3
        val sway = sin(t * 4 + 2f * i) * radius * .27f
        val h = (2f - abs(i - 2) * .27f + sin(7 * t + i * 2f) * .27f) * radius
        val w = radius * .46f
        val flame = Path().apply {
            moveTo(x - w, thumb.y)
            cubicTo(x - w, thumb.y - h * .65f, x + sway, thumb.y - h * .5f, x - sway, thumb.y - h)
            cubicTo(x - sway * .5f, thumb.y - h * .52f, x + w * 1.3f, thumb.y - h * .7f, x + w, thumb.y)
            close()
        }
        drawPath(flame, fire)
        val rise = (t / cycle * 4 + i * .37f) % 1f
        drawCircle(Color(0xFFFFA831).copy(alpha = 1 - rise), 1.3.dp.toPx(),
            Offset(x + sway, thumb.y - (1.46f + 1.2f * rise) * radius))
    }
}
