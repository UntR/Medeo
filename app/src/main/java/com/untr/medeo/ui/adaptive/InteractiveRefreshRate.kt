package com.untr.medeo.ui.adaptive

import android.os.Build
import android.view.View

internal fun View.requestInteractiveRefreshRate(): (() -> Unit)? {
    if (Build.VERSION.SDK_INT < 35) return null
    val display = display ?: return null
    val currentMode = display.mode
    val refreshRate = display.supportedModes.asSequence()
        .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
        .map { it.refreshRate }
        .filter { it > 60.5f && it <= 120.5f }
        .maxOrNull() ?: return null
    val previousRate = requestedFrameRate
    if (previousRate >= refreshRate) return null
    requestedFrameRate = refreshRate
    invalidate()
    return {
        if (requestedFrameRate == refreshRate) {
            requestedFrameRate = previousRate
            invalidate()
        }
    }
}
