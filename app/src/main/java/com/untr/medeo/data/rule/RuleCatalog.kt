package com.untr.medeo.data.rule

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.untr.medeo.data.api.VodSource
import java.security.MessageDigest
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class RuleKind(val directory: String) {
    @Json(name = "cms") CMS("cms"),
    @Json(name = "xpath") XPATH("xpath"),
    @Json(name = "api") API("api")
}

@JsonClass(generateAdapter = true)
data class RuleIndex(
    val schemaVersion: Int,
    val updatedAt: Long,
    val rules: List<RuleEntry>
) {
    fun validate() {
        require(schemaVersion == 1) { "不支持此规则目录格式" }
        require(updatedAt > 0 && rules.size <= 128) { "规则目录时间或条数无效" }
        val ids = mutableSetOf<String>()
        rules.forEach { entry ->
            require(entry.isValid() && ids.add(entry.id)) { "规则目录有无效或重复的条目" }
        }
    }
}

@JsonClass(generateAdapter = true)
data class RuleEntry(
    val id: String,
    val name: String,
    val kind: RuleKind,
    val version: String,
    val apiLevel: Int,
    val minAppVersion: Int = 0,
    val lastUpdate: Long,
    val deprecated: Boolean = false,
    val tags: List<String> = emptyList(),
    val author: String? = null,
    val sha256: String? = null
) {
    fun isCompatible(appVersion: Int): Boolean =
        kind == RuleKind.CMS && apiLevel <= 1 && minAppVersion <= appVersion

    internal fun isValid(): Boolean =
        RULE_ID.matches(id) && name.isNotBlank() && version.isNotBlank() &&
            apiLevel >= 1 && minAppVersion >= 0 && lastUpdate > 0 &&
            (sha256 == null || SHA256.matches(sha256))

    internal fun url(indexUrl: HttpUrl): HttpUrl = indexUrl.newBuilder()
        .removePathSegment(indexUrl.pathSize - 1)
        .addPathSegment(kind.directory)
        .addPathSegment("$id.json")
        .query(null)
        .fragment(null)
        .build()

    internal fun verify(bytes: ByteArray) {
        if (sha256 == null) return
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        require(sha256.equals(digest, ignoreCase = true)) { "$id 的 SHA-256 校验失败" }
    }
}

@JsonClass(generateAdapter = true)
data class RuleSource(
    val schemaVersion: Int,
    val id: String,
    val name: String,
    val kind: RuleKind,
    val version: String,
    val apiLevel: Int,
    val minAppVersion: Int = 0,
    val lastUpdate: Long? = null,
    val deprecated: Boolean = false,
    val tags: List<String> = emptyList(),
    val author: String? = null,
    val defaultEnabled: Boolean = false,
    val cms: CmsRuleConfig,
    val request: RuleRequestDefaults = RuleRequestDefaults(),
    val resolver: RuleResolver
) {
    fun toVodSource(appVersion: Int, entry: RuleEntry? = null): VodSource {
        require(schemaVersion == 1 && RULE_ID.matches(id) && name.isNotBlank() &&
            version.isNotBlank() && !deprecated && kind == RuleKind.CMS &&
            apiLevel == 1 && minAppVersion in 0..appVersion &&
            (lastUpdate == null || lastUpdate > 0)
        ) { "规则 $id 无效或与当前版本不兼容" }
        if (entry != null) {
            require(
                id == entry.id && kind == entry.kind && name == entry.name && version == entry.version &&
                    apiLevel == entry.apiLevel && minAppVersion == entry.minAppVersion &&
                    (lastUpdate == null || lastUpdate == entry.lastUpdate) &&
                    deprecated == entry.deprecated && tags == entry.tags && author == entry.author
            ) { "规则 $id 与目录元数据不一致" }
        }
        require(
            cms.listAc == "list" && cms.detailAc == "detail" && cms.format == "json" &&
                resolver.type == "direct" && request == RuleRequestDefaults()
        ) { "规则 $id 使用了当前版本不支持的 CMS 参数" }
        val url = cms.baseUrl.toRuleHttpUrl()
        require(url != null && url.query == null) { "规则 $id 的 CMS 地址无效" }
        return VodSource(id, name, url.toString(), defaultEnabled, ruleVersion = version, isRemote = entry != null)
    }
}

@JsonClass(generateAdapter = true)
data class CmsRuleConfig(
    val baseUrl: String,
    val listAc: String = "list",
    val detailAc: String = "detail",
    val format: String = "json"
)

@JsonClass(generateAdapter = true)
data class RuleRequestDefaults(
    val userAgent: String = "",
    val referer: String = "",
    val headers: Map<String, String> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class RuleResolver(val type: String)

@JsonClass(generateAdapter = true)
data class InstalledRuleSet(
    val sources: List<VodSource>,
    val index: RuleIndex? = null,
    val legacyVersion: Int? = null
)

@JsonClass(generateAdapter = true)
data class LocalRuleSet(val rules: List<RuleSource> = emptyList())

internal data class RuleDiff(
    val added: List<RuleEntry>,
    val updated: List<RuleEntry>,
    val deprecated: List<RuleEntry>,
    val removedIds: List<String>
)

internal fun ruleDiff(index: RuleIndex, current: InstalledRuleSet?): RuleDiff {
    val old = current?.index?.rules.orEmpty().associateBy { it.id }
    val oldIds = old.keys + current?.sources.orEmpty().map { it.id }
    val nextIds = index.rules.mapTo(hashSetOf()) { it.id }
    return RuleDiff(
        added = index.rules.filter { !it.deprecated && it.id !in oldIds },
        updated = index.rules.filter { !it.deprecated && it.id in oldIds && old[it.id] != it },
        deprecated = index.rules.filter { it.deprecated && old[it.id]?.deprecated != true },
        removedIds = oldIds.filter { it !in nextIds }
    )
}

internal fun newlyEnabledSourceIds(
    sources: List<VodSource>,
    knownIds: Set<String>
): Set<String> = sources.filter { it.defaultEnabled && it.id !in knownIds }.mapTo(linkedSetOf()) { it.id }

internal fun String.toRuleHttpUrl(): HttpUrl? =
    takeIf { startsWith("http://", ignoreCase = true) || startsWith("https://", ignoreCase = true) }
        ?.toHttpUrlOrNull()
        ?.takeIf { it.username.isEmpty() && it.password.isEmpty() && it.fragment == null }

internal val RULE_ID = Regex("[A-Za-z0-9_-]{2,32}")
private val SHA256 = Regex("[A-Fa-f0-9]{64}")
