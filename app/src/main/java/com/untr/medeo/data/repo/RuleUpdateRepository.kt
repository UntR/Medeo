package com.untr.medeo.data.repo

import com.squareup.moshi.Moshi
import com.untr.medeo.BuildConfig
import com.untr.medeo.data.api.RemoteSourceManifest
import com.untr.medeo.data.api.readLegacySources
import com.untr.medeo.data.local.SettingsStore
import com.untr.medeo.data.rule.InstalledRuleSet
import com.untr.medeo.data.rule.RuleEntry
import com.untr.medeo.data.rule.RuleIndex
import com.untr.medeo.data.rule.RuleSource
import com.untr.medeo.data.rule.ruleDiff
import com.untr.medeo.data.rule.toRuleHttpUrl
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal data class RuleUpdatePreview(
    val url: HttpUrl,
    val revision: Long,
    val index: RuleIndex?,
    val legacyRules: InstalledRuleSet?,
    val entriesToInstall: List<RuleEntry>,
    val changes: List<String>
)

@Singleton
class RuleUpdateRepository @Inject constructor(
    moshi: Moshi,
    private val settingsStore: SettingsStore
) {
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()
    private val objectAdapter = moshi.adapter(Map::class.java)
    private val indexAdapter = moshi.adapter(RuleIndex::class.java)
    private val ruleAdapter = moshi.adapter(RuleSource::class.java).failOnUnknown()
    private val legacyAdapter = moshi.adapter(RemoteSourceManifest::class.java)

    suspend fun importRule(json: String) {
        settingsStore.saveLocalRule(validateImport(json))
    }

    fun validateImport(json: String): RuleSource {
        require(json.toByteArray(Charsets.UTF_8).size <= 16 * 1024) { "规则不能超过 16 KiB" }
        val fields = requireNotNull(objectAdapter.fromJson(json)) { "规则为空" }
        require(fields["kind"] == "cms" && fields.containsKey("schemaVersion")) {
            "请导入 Medeo CMS JSON 规则"
        }
        val rule = requireNotNull(ruleAdapter.fromJson(json)) { "规则为空" }
        rule.toVodSource(BuildConfig.VERSION_CODE)
        return rule
    }

    suspend fun removeLocalRule(id: String) = settingsStore.removeLocalRule(id)

    suspend fun exportRule(source: com.untr.medeo.data.api.VodSource): String {
        val settings = settingsStore.settings.first()
        val rule = settings.localRules.firstOrNull { it.id == source.id } ?: RuleSource(
            schemaVersion = 1, id = source.id, name = source.name,
            kind = com.untr.medeo.data.rule.RuleKind.CMS, version = source.ruleVersion ?: "1.0.0",
            apiLevel = 1, defaultEnabled = source.id in settings.enabledSourceIds,
            cms = com.untr.medeo.data.rule.CmsRuleConfig(source.baseUrl),
            resolver = com.untr.medeo.data.rule.RuleResolver("direct")
        )
        return ruleAdapter.indent("  ").toJson(rule)
    }

    internal suspend fun preview(rawUrl: String): RuleUpdatePreview = withContext(Dispatchers.IO) {
        val url = requireNotNull(rawUrl.trim().toRuleHttpUrl()) { "请输入有效的 HTTP(S) 规则目录地址" }
        val settings = settingsStore.settings.first()
        val current = settings.installedRules ?: settings.remoteSourceManifestJson?.let {
            InstalledRuleSet(readLegacySources(it, legacyAdapter))
        }
        val json = fetch(url, 256 * 1024).toString(Charsets.UTF_8)
        val fields = requireNotNull(objectAdapter.fromJson(json)) { "规则目录为空" }
        if ("schemaVersion" !in fields && "sources" in fields) {
            val manifest = requireNotNull(legacyAdapter.fromJson(json))
            val sources = manifest.sources.map { dto ->
                requireNotNull(dto.toVodSource()) { "旧版清单包含无效数据源" }
            }
            require(manifest.version == 1 && sources.size in 1..128 &&
                sources.map { it.id }.toSet().size == sources.size
            ) { "旧版清单版本、条数或 ID 无效" }
            val oldSources = current?.sources.orEmpty().associateBy { it.id }
            val newIds = sources.mapTo(hashSetOf()) { it.id }
            val changes = sources.mapNotNull { source ->
                when (oldSources[source.id]) {
                    null -> "新增 · ${source.name}"
                    source -> null
                    else -> "更新 · ${source.name}"
                }
            } + oldSources.values.filter { it.id !in newIds }.map { "移除 · ${it.name}" }
            return@withContext RuleUpdatePreview(
                url, settings.ruleSetRevision, null,
                InstalledRuleSet(sources, legacyVersion = manifest.version),
                emptyList(), changes
            )
        }
        val index = requireNotNull(indexAdapter.fromJson(json)) { "规则目录为空" }
        index.validate()
        val active = index.rules.filterNot { it.deprecated }
        val (compatible, incompatible) = active.partition { it.isCompatible(BuildConfig.VERSION_CODE) }
        require(compatible.isEmpty() || url.pathSegments.last().isNotEmpty()) { "请填写 index.json 的完整地址" }
        val diff = ruleDiff(index, current)
        val changes = diff.added.filter { it in compatible }.map { it.describe("新增") } +
            diff.updated.filter { it in compatible }.map { it.describe("更新") } +
            diff.deprecated.map { it.describe("弃用") } +
            diff.removedIds.map { "移除 · $it" } +
            incompatible.map { it.describe("当前版本不支持") }
        RuleUpdatePreview(url, settings.ruleSetRevision, index, null, compatible, changes)
    }

    internal suspend fun apply(preview: RuleUpdatePreview): Int = withContext(Dispatchers.IO) {
        val installed = preview.legacyRules ?: requireNotNull(withTimeoutOrNull(60_000) {
            val sources = preview.entriesToInstall.map { entry ->
                ensureActive()
                val bytes = fetch(entry.url(preview.url), 16 * 1024)
                entry.verify(bytes)
                val rule = requireNotNull(ruleAdapter.fromJson(bytes.toString(Charsets.UTF_8))) {
                    "规则 ${entry.id} 为空"
                }
                rule.toVodSource(BuildConfig.VERSION_CODE, entry)
            }
            InstalledRuleSet(sources, preview.index)
        }) { "下载规则超时，请重试" }
        settingsStore.installRules(preview.url.toString(), installed, preview.revision)
        installed.sources.size
    }

    suspend fun clearRemoteSources() {
        settingsStore.clearRemoteSourceManifest()
    }

    private fun fetch(url: HttpUrl, limit: Int): ByteArray {
        val request = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw RuleDownloadException("规则请求失败（HTTP ${response.code}）")
            val body = response.body ?: throw RuleDownloadException("规则响应为空")
            val source = body.source()
            if (body.contentLength() > limit || source.request(limit + 1L)) {
                throw RuleDownloadException("规则响应超过体积限制")
            }
            source.readByteArray()
        }
    }
}

internal class RuleDownloadException(message: String) : IOException(message)

private fun RuleEntry.describe(action: String): String {
    val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        .format(java.util.Date(lastUpdate))
    val byline = author?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    return "$action · $name $version · $date$byline"
}
