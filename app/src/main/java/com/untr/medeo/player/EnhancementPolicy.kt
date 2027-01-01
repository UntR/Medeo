package com.untr.medeo.player

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class EnhancementLevel(val label: String) { Auto("自动"), Fast("效率"), Quality("质量") }

internal data class EnhancementSettings(
    val upscale: Boolean = false,
    val interpolate: Boolean = false,
    val level: EnhancementLevel = EnhancementLevel.Auto,
    val compare: Boolean = false
) {
    val enabled get() = upscale || interpolate
    val label get() = when {
        upscale && interpolate -> "超分 + 补帧"
        upscale -> "空间超分"
        interpolate -> "运动补帧"
        else -> "原画"
    }
}

internal enum class Chip(val label: String, val fastBlock: Int, val qualityBlock: Int) {
    Snapdragon("骁龙", 8, 6), Dimensity("天玑", 10, 8), Generic("通用", 8, 6)
}

internal data class GpuProfile(val chip: Chip, val preferQuality: Boolean)

internal fun gpuProfile(soc: String): GpuProfile {
    val name = soc.uppercase()
    val sm = Regex("SM[ -]?(\\d{4})").find(name)?.groupValues?.get(1)?.toInt()
    val mt = Regex("MT[ -]?(\\d{4})").find(name)?.groupValues?.get(1)?.toInt()
    return when {
        sm != null || "QUALCOMM" in name || "QCOM" in name || "SNAPDRAGON" in name ->
            GpuProfile(Chip.Snapdragon, sm != null && sm in 8750..8999 ||
                Regex("8 *(ELITE|GEN *[56])").containsMatchIn(name))
        mt != null || "MEDIATEK" in name || "DIMENSITY" in name ->
            GpuProfile(Chip.Dimensity, mt != null && mt in 6991..6999 ||
                Regex("DIMENSITY *9[4-9]\\d{2}").containsMatchIn(name))
        else -> GpuProfile(Chip.Generic, false)
    }
}

internal data class VideoInput(
    val width: Int, val height: Int, val fps: Float,
    val bypassReason: String? = null, val sdrVideoTransfer: Boolean = true
)

internal data class EnhancementPlan(
    val input: VideoInput,
    val width: Int, val height: Int,
    val upscale: Boolean, val interpolate: Boolean,
    val quality: Boolean, val block: Int
) {
    val label get() = EnhancementSettings(upscale, interpolate).label + " · " +
        (if (quality) EnhancementLevel.Quality else EnhancementLevel.Fast).label
}

internal data class EnhancementDecision(val plan: EnhancementPlan?, val reason: String = "")

internal fun canDouble(fps: Float) = listOf(24, 25, 30).any { abs(fps - it) < 0.2f }

internal fun enhancementPlan(
    settings: EnhancementSettings, profile: GpuProfile, input: VideoInput?,
    viewWidth: Int, viewHeight: Int, refreshHz: Float,
    speed: Float, pip: Boolean, hot: Boolean
): EnhancementDecision {
    fun original(reason: String) = EnhancementDecision(null, reason)
    if (!settings.enabled) return original("")
    if (hot) return original("设备过热")
    if (pip) return original("画中画")
    if (speed != 1f) return original("仅支持 1 倍速")
    if (input == null || input.width <= 0 || input.height <= 0 || viewWidth <= 0 || viewHeight <= 0)
        return original("等待视频")
    input.bypassReason?.let { return original(it) }
    if (maxOf(input.width, input.height) > 1920 || minOf(input.width, input.height) > 1080)
        return original("片源超过 1080p")

    val quality = when (settings.level) {
        EnhancementLevel.Auto -> profile.preferQuality
        EnhancementLevel.Fast -> false
        EnhancementLevel.Quality -> true
    }
    val limit = if (quality) 1440 else 1080
    val scale = minOf(1f, limit.toFloat() / minOf(viewWidth, viewHeight),
        (limit * 16f / 9f) / maxOf(viewWidth, viewHeight))
    val outWidth = (viewWidth * scale).roundToInt()
    val outHeight = (viewHeight * scale).roundToInt()
    // The detail pass also works at 1:1, including a 1080p source at the fast output limit.
    val upscale = settings.upscale && outWidth >= input.width && outHeight >= input.height
    val interpolate = settings.interpolate && canDouble(input.fps) && refreshHz + 0.5f >= input.fps * 2
    val reason = when {
        settings.interpolate && input.fps <= 0 -> "正在识别帧率"
        settings.interpolate && !canDouble(input.fps) -> "仅补 24 / 25 / 30 帧"
        settings.interpolate && !interpolate -> "屏幕刷新率不足"
        settings.upscale && !upscale -> "缩小画面时暂停超分"
        else -> ""
    }
    if (!upscale && !interpolate) return original(reason)
    return EnhancementDecision(EnhancementPlan(
        input, if (upscale) outWidth else input.width, if (upscale) outHeight else input.height,
        upscale, interpolate, quality, if (quality) profile.chip.qualityBlock else profile.chip.fastBlock
    ), reason)
}

// Media3 schedules the decoder against the display vsync. Reconstruct the uniform
// source cadence from PTS within a vsync, re-anchoring after a seek, gap or stall.
internal class FrameClock(fps: Float) {
    private val intervalUs = if (fps > 0) (1_000_000f / fps).roundToInt() else 0
    private var lastPtsUs = Long.MIN_VALUE
    private var lastTargetNs = 0L

    fun reset() { lastPtsUs = Long.MIN_VALUE }

    fun next(ptsUs: Long, releaseNs: Long): Long? {
        val delta = ptsUs - lastPtsUs
        val predicted = lastTargetNs + delta * 1000
        val continuous = lastPtsUs != Long.MIN_VALUE && intervalUs > 0 &&
            abs(delta - intervalUs) <= 2_000 && abs(predicted - releaseNs) <= 20_000_000
        lastPtsUs = ptsUs
        lastTargetNs = if (continuous) predicted else releaseNs
        return if (continuous) predicted - delta * 500 else null
    }

    val targetNs get() = lastTargetNs
}

// HLS often omits FRAME-RATE. Use consecutive presentation times, never the
// wall-clock pace of decoder callbacks or the screen refresh rate.
internal class SourceCadence {
    private var first = 0L
    private var last = 0L
    private var count = 0

    fun sample(ptsUs: Long): Float? {
        val delta = ptsUs - last
        if (count == 0 || delta !in 10_000..100_000 ||
            count > 1 && abs(delta - (last - first) / (count - 1)) > 2_000) {
            first = ptsUs
            count = 0
        }
        last = ptsUs
        count++
        return if (count == 9) 8_000_000f / (ptsUs - first) else null
    }
}

internal fun EnhancementPlan.reduce(settings: EnhancementSettings) = when {
    quality -> settings.copy(level = EnhancementLevel.Fast)
    upscale && interpolate -> settings.copy(interpolate = false)
    else -> EnhancementSettings()
}
