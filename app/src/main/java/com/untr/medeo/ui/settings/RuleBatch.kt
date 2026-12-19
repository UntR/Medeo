package com.untr.medeo.ui.settings

import com.untr.medeo.data.local.SourceHealthStatus
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class RuleBatch(
    val total: Int,
    val results: Map<String, SourceHealthStatus> = emptyMap()
) {
    val failed = results.filterValues { it == SourceHealthStatus.UNAVAILABLE }.keys
    val available = results.keys - failed
    val running get() = results.size < total

    fun target(enabled: Set<String>, closeOnly: Boolean): Set<String> {
        if (running || available.isEmpty()) return enabled
        val retained = enabled - failed
        return if (closeOnly) retained else retained + available
    }
}

internal suspend fun <T> testInBatches(items: List<T>, test: suspend (T) -> Unit) = coroutineScope {
    val permits = Semaphore(6)
    items.forEach { item -> launch { permits.withPermit { test(item) } } }
}
