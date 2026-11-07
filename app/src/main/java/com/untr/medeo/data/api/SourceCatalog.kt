package com.untr.medeo.data.api

import com.untr.medeo.data.local.SettingsStore
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.untr.medeo.data.local.AppSettings
import com.untr.medeo.data.rule.RULE_ID
import com.untr.medeo.data.rule.toRuleHttpUrl
import com.untr.medeo.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class SourceCatalog @Inject constructor(
    private val settingsStore: SettingsStore,
    moshi: Moshi
) {
    private val manifestAdapter = moshi.adapter(RemoteSourceManifest::class.java)

    val sources: Flow<List<VodSource>> = settingsStore.settings
        .map(::mergeSources)
        .distinctUntilChanged()

    suspend fun sources(): List<VodSource> =
        sources.first()

    suspend fun enabledSources(): List<VodSource> {
        settingsStore.ensureSourceListVersion()
        val settings = settingsStore.settings.first()
        return mergeSources(settings).filter { source -> source.id in settings.enabledSourceIds }
    }

    suspend fun sourceById(sourceId: String): VodSource? =
        sources().firstOrNull { source -> source.id == sourceId }

    fun playbackPriority(sourceId: String): Int {
        val builtin = settingsStore.builtinSources
        val explicitPriority = builtin.indexOfFirst { it.id == sourceId }
        return if (explicitPriority >= 0) explicitPriority else builtin.size
    }

    private fun mergeSources(settings: AppSettings): List<VodSource> {
        val remote = settings.installedRules?.sources
            ?: readLegacySources(settings.remoteSourceManifestJson, manifestAdapter)
        val local = settings.localRules.mapNotNull { rule ->
            runCatching { rule.toVodSource(BuildConfig.VERSION_CODE).copy(isLocal = true) }.getOrNull()
        }
        return mergeVodSources(settingsStore.builtinSources, remote + local)
    }
}
internal fun mergeVodSources(
    builtinSources: List<VodSource>,
    remoteSources: List<VodSource>
): List<VodSource> = (builtinSources + remoteSources).associateBy { it.id }.values.toList()

internal fun readLegacySources(
    json: String?,
    adapter: JsonAdapter<RemoteSourceManifest>
): List<VodSource> = json?.let { raw ->
    runCatching { adapter.fromJson(raw) }.getOrNull()?.sources?.mapNotNull { it.toVodSource() }
}.orEmpty()

@JsonClass(generateAdapter = true)
data class RemoteSourceManifest(
    val version: Int = 1,
    val sources: List<RemoteVodSource> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteVodSource(
    val id: String,
    val name: String,
    @Json(name = "base_url")
    val baseUrl: String? = null,
    @Json(name = "baseUrl")
    val camelBaseUrl: String? = null,
    @Json(name = "default_enabled")
    val defaultEnabled: Boolean? = null,
    @Json(name = "defaultEnabled")
    val camelDefaultEnabled: Boolean? = null,
    @Json(name = "needs_https_bypass")
    val needsHttpsBypass: Boolean? = null,
    @Json(name = "needsHttpsBypass")
    val camelNeedsHttpsBypass: Boolean? = null
) {
    fun toVodSource(): VodSource? {
        val cleanId = id.trim()
        val cleanName = name.trim()
        val url = (baseUrl ?: camelBaseUrl).orEmpty().trim().toRuleHttpUrl()
        if (!RULE_ID.matches(cleanId) || cleanName.isBlank()) return null
        if (url == null || url.query != null) return null

        return VodSource(
            id = cleanId,
            name = cleanName,
            baseUrl = url.toString(),
            defaultEnabled = defaultEnabled ?: camelDefaultEnabled ?: false,
            needsHttpsBypass = needsHttpsBypass ?: camelNeedsHttpsBypass ?: false,
            isRemote = true
        )
    }
}
