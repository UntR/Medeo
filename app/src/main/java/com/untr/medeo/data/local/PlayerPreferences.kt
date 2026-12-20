package com.untr.medeo.data.local

import com.squareup.moshi.JsonClass
import kotlin.math.roundToInt

@JsonClass(generateAdapter = true)
data class PlayerPreferences(
    val smartSwitch: Boolean = true,
    val autoplay: Boolean = true,
    val autoPip: Boolean = false,
    val resize: Int = 0,
    val doubleTapSeconds: Int = 10,
    val boost: Float = 2f,
    val swipeSeek: Boolean = true,
    val verticalGestures: Boolean = true,
    val pinch: Boolean = true,
    val subtitleSize: Int = 100,
    val subtitleColor: Int = 0,
    val subtitleBottom: Int = 8,
    val skip: Map<String, SkipTimes> = emptyMap(),
    val bookmarks: Map<String, List<Long>> = emptyMap(),
    val lines: Map<String, List<LineSample>> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class SkipTimes(val intro: Int = 0, val outro: Int = 0)

@JsonClass(generateAdapter = true)
data class LineSample(val success: Boolean, val firstFrame: Long?, val stalls: Int)

fun List<LineSample>.lineScore(): Int? {
    if (size < 3) return null
    val starts = mapNotNull { it.firstFrame }
    val startScore = if (starts.isEmpty()) 0.0 else (1 - starts.average() / 6000).coerceIn(0.0, 1.0)
    val smooth = count { it.success && it.stalls == 0 }.toDouble() / size
    val recent = takeLast(3)
    return (35.0 * count { it.success } / size + 25 * startScore + 25 * smooth +
        15.0 * recent.count { it.success } / recent.size).roundToInt()
}
