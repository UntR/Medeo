package com.untr.medeo.data.local

import android.content.Context
import kotlin.math.roundToInt
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.untr.medeo.BuildConfig
import com.untr.medeo.data.api.RemoteSourceManifest
import com.untr.medeo.data.api.VodSource
import com.untr.medeo.data.api.readLegacySources
import com.untr.medeo.data.model.HotContentType
import com.untr.medeo.data.rule.InstalledRuleSet
import com.untr.medeo.data.rule.RuleSource
import com.untr.medeo.data.rule.LocalRuleSet
import com.untr.medeo.data.rule.newlyEnabledSourceIds
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

data class AppSettings(
    val enabledSourceIds: Set<String>,
    val mediaCacheMb: Int,
    val imageCacheMb: Int,
    val httpCacheMb: Int,
    val wifiOnlyPlay: Boolean,
    val sourceManifestUrl: String,
    val remoteSourceManifestJson: String?,
    val remoteSourceManifestUpdatedAt: Long?,
    val disclaimerAccepted: Boolean,
    val themeMode: AppThemeMode,
    val installedRules: InstalledRuleSet? = null,
    val ruleSetRevision: Long = 0,
    val localRules: List<RuleSource> = emptyList(),
    val playbackSpeed: Float = 1f
)

enum class AppThemeMode {
    DAY,
    NIGHT;

    companion object {
        fun fromStoredValue(value: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DAY
    }
}

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
    moshi: Moshi
) : HotListCacheStorage {
    private val playerAdapter = moshi.adapter(PlayerPreferences::class.java)
    private val playerKey = stringPreferencesKey("player_preferences_v1")

    internal suspend fun playerPreferences(): PlayerPreferences =
        context.settingsDataStore.data.first()[playerKey]?.let(playerAdapter::fromJson) ?: PlayerPreferences()

    internal suspend fun savePlayerPreferences(value: PlayerPreferences) {
        context.settingsDataStore.edit { it[playerKey] = playerAdapter.toJson(value) }
    }

    private val hotListCacheAdapter = moshi.adapter(HotListCachePayload::class.java)
    private val hotListCachesAdapter = moshi.adapter(HotListCacheCollection::class.java)
    private val sourceHealthAdapter = moshi.adapter(SourceHealthPayload::class.java)
    private val legacyManifestAdapter = moshi.adapter(RemoteSourceManifest::class.java)
    private val installedRulesAdapter = moshi.adapter(InstalledRuleSet::class.java)
    private val localRulesAdapter = moshi.adapter(LocalRuleSet::class.java)
    internal val builtinSources: List<VodSource> by lazy {
        val adapter = moshi.adapter(RuleSource::class.java).failOnUnknown()
        val ids = context.assets.open("medeo-rules/builtin.txt").bufferedReader().use { it.readLines() }
        ids.filter { it.isNotBlank() }.map { id ->
            val json = context.assets.open("medeo-rules/cms/$id.json").bufferedReader().use { it.readText() }
            val rule = requireNotNull(adapter.fromJson(json))
            require(rule.id == id)
            rule.toVodSource(BuildConfig.VERSION_CODE)
        }
    }
    private val defaultEnabledSourceIds by lazy {
        builtinSources.filter { it.defaultEnabled }.mapTo(linkedSetOf()) { it.id }
    }
    private val builtinSourceIds by lazy { builtinSources.mapTo(hashSetOf()) { it.id } }

    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .map { preferences ->
            AppSettings(
                enabledSourceIds = preferences[Keys.ENABLED_SOURCES] ?: defaultEnabledSourceIds,
                mediaCacheMb = mediaCacheMb(preferences[Keys.MEDIA_CACHE_MB]),
                imageCacheMb = imageCacheMb(preferences[Keys.IMAGE_CACHE_MB]),
                httpCacheMb = httpCacheMb(preferences[Keys.HTTP_CACHE_MB]),
                playbackSpeed = (preferences[Keys.SPEED_PERCENT] ?: 100) / 100f,
                wifiOnlyPlay = preferences[Keys.WIFI_ONLY_PLAY] ?: false,
                sourceManifestUrl = preferences[Keys.SOURCE_MANIFEST_URL].orEmpty(),
                remoteSourceManifestJson = preferences[Keys.REMOTE_SOURCE_MANIFEST_JSON],
                remoteSourceManifestUpdatedAt = preferences[Keys.REMOTE_SOURCE_MANIFEST_UPDATED_AT],
                disclaimerAccepted = preferences[Keys.DISCLAIMER_ACCEPTED] ?: false,
                themeMode = AppThemeMode.fromStoredValue(preferences[Keys.THEME_MODE]),
                installedRules = decodeInstalledRules(preferences[Keys.INSTALLED_RULES]),
                ruleSetRevision = preferences[Keys.RULE_SET_REVISION] ?: 0,
                localRules = decodeLocalRules(preferences[Keys.LOCAL_RULES])
            )
        }

    val searchHistory: Flow<List<String>> = context.settingsDataStore.data
        .map { preferences -> decodeSearchHistory(preferences[Keys.SEARCH_HISTORY].orEmpty()) }

    val sourceHealth: Flow<Map<String, SourceHealthRecord>> = context.settingsDataStore.data
        .map { preferences ->
            decodeSourceHealth(preferences[Keys.SOURCE_HEALTH_JSON]).bySourceId()
        }

    suspend fun ensureSourceListVersion() {
        context.settingsDataStore.edit { preferences ->
            val version = preferences[Keys.SOURCE_LIST_VERSION] ?: 0
            if (version < CURRENT_SOURCE_LIST_VERSION) {
                if (preferences[Keys.ENABLED_SOURCES] == null) {
                    preferences[Keys.ENABLED_SOURCES] = defaultEnabledSourceIds
                }
                preferences[Keys.SOURCE_LIST_VERSION] = CURRENT_SOURCE_LIST_VERSION
            }
        }
    }

    suspend fun mediaCacheBytes(): Long =
        settings.map { it.mediaCacheMb.toLong() * BYTES_PER_MB }.first()

    suspend fun imageCacheBytes(): Long =
        settings.map { it.imageCacheMb.toLong() * BYTES_PER_MB }.first()

    suspend fun httpCacheBytes(): Long =
        settings.map { it.httpCacheMb.toLong() * BYTES_PER_MB }.first()

    suspend fun wifiOnlyPlay(): Boolean =
        settings.map { it.wifiOnlyPlay }.first()

    suspend fun homeContentType(): HotContentType =
        context.settingsDataStore.data
            .map { preferences ->
                HotContentType.fromStoredValue(preferences[Keys.HOME_CONTENT_KIND])
            }
            .first()

    suspend fun setPlaybackSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.SPEED_PERCENT] = (speed * 100).roundToInt() }
    }

    internal suspend fun replaceEnabledSources(expected: AppSettings, ids: Set<String>): Boolean {
        var applied = false
        context.settingsDataStore.edit { prefs ->
            if ((prefs[Keys.ENABLED_SOURCES] ?: defaultEnabledSourceIds) == expected.enabledSourceIds &&
                (prefs[Keys.RULE_SET_REVISION] ?: 0L) == expected.ruleSetRevision &&
                decodeLocalRules(prefs[Keys.LOCAL_RULES]) == expected.localRules
            ) {
                prefs[Keys.ENABLED_SOURCES] = ids
                applied = true
            }
        }
        return applied
    }

    suspend fun setSourceEnabled(sourceId: String, enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            val current = preferences[Keys.ENABLED_SOURCES] ?: defaultEnabledSourceIds
            preferences[Keys.ENABLED_SOURCES] = if (enabled) {
                current + sourceId
            } else {
                current - sourceId
            }
        }
    }

    suspend fun setWifiOnlyPlay(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.WIFI_ONLY_PLAY] = enabled
        }
    }

    suspend fun setHomeContentType(contentType: HotContentType) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.HOME_CONTENT_KIND] = contentType.name
        }
    }

    suspend fun setMediaCacheMb(valueMb: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.MEDIA_CACHE_MB] = mediaCacheMb(valueMb)
        }
    }

    suspend fun setImageCacheMb(valueMb: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.IMAGE_CACHE_MB] = imageCacheMb(valueMb)
        }
    }

    suspend fun setDisclaimerAccepted(accepted: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.DISCLAIMER_ACCEPTED] = accepted
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setSourceManifestUrl(url: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.SOURCE_MANIFEST_URL] = url.trim()
        }
    }

    internal suspend fun installRules(url: String, rules: InstalledRuleSet, expectedRevision: Long) {
        context.settingsDataStore.edit { preferences ->
            val revision = preferences[Keys.RULE_SET_REVISION] ?: 0
            require(revision == expectedRevision) { "规则已发生变化，请重新检查" }
            val knownIds = knownRuleIds(preferences)
            val enabled = preferences[Keys.ENABLED_SOURCES] ?: defaultEnabledSourceIds
            preferences[Keys.ENABLED_SOURCES] = enabled + newlyEnabledSourceIds(rules.sources, knownIds)
            preferences[Keys.KNOWN_RULE_IDS] = knownIds + rules.sources.map { it.id }
            preferences[Keys.SOURCE_MANIFEST_URL] = url
            preferences[Keys.INSTALLED_RULES] = installedRulesAdapter.toJson(rules)
            preferences.remove(Keys.REMOTE_SOURCE_MANIFEST_JSON)
            preferences[Keys.REMOTE_SOURCE_MANIFEST_UPDATED_AT] = System.currentTimeMillis()
            preferences[Keys.RULE_SET_REVISION] = revision + 1
        }
    }

    suspend fun clearRemoteSourceManifest() {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.KNOWN_RULE_IDS] = knownRuleIds(preferences)
            preferences[Keys.RULE_SET_REVISION] = (preferences[Keys.RULE_SET_REVISION] ?: 0) + 1
            preferences.remove(Keys.INSTALLED_RULES)
            preferences.remove(Keys.REMOTE_SOURCE_MANIFEST_JSON)
            preferences.remove(Keys.REMOTE_SOURCE_MANIFEST_UPDATED_AT)
        }
    }

    private fun knownRuleIds(preferences: Preferences): Set<String> {
        val installed = decodeInstalledRules(preferences[Keys.INSTALLED_RULES])?.sources
            ?: readLegacySources(preferences[Keys.REMOTE_SOURCE_MANIFEST_JSON], legacyManifestAdapter)
        return builtinSourceIds + preferences[Keys.KNOWN_RULE_IDS].orEmpty() + installed.map { it.id }
    }

    private fun decodeInstalledRules(raw: String?): InstalledRuleSet? =
        raw?.let { runCatching { installedRulesAdapter.fromJson(it) }.getOrNull() }

    internal suspend fun saveLocalRule(rule: RuleSource) {
        rule.toVodSource(BuildConfig.VERSION_CODE)
        context.settingsDataStore.edit { preferences ->
            val rules = decodeLocalRules(preferences[Keys.LOCAL_RULES])
            require(rules.size < 128 || rules.any { it.id == rule.id }) { "本地规则最多 128 条" }
            val knownIds = knownRuleIds(preferences) + rules.map { it.id }
            val enabled = preferences[Keys.ENABLED_SOURCES] ?: defaultEnabledSourceIds
            preferences[Keys.ENABLED_SOURCES] =
                enabled + newlyEnabledSourceIds(listOf(rule.toVodSource(BuildConfig.VERSION_CODE)), knownIds)
            preferences[Keys.KNOWN_RULE_IDS] = knownIds + rule.id
            preferences[Keys.LOCAL_RULES] = localRulesAdapter.toJson(
                LocalRuleSet(rules.filterNot { it.id == rule.id } + rule)
            )
        }
    }

    internal suspend fun removeLocalRule(id: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.LOCAL_RULES] = localRulesAdapter.toJson(
                LocalRuleSet(decodeLocalRules(preferences[Keys.LOCAL_RULES]).filterNot { it.id == id })
            )
        }
    }

    private fun decodeLocalRules(raw: String?): List<RuleSource> =
        raw?.let { runCatching { localRulesAdapter.fromJson(it)?.rules }.getOrNull() }.orEmpty()

    override suspend fun hotListCache(contentType: HotContentType): HotListCachePayload? =
        context.settingsDataStore.data
            .map { preferences ->
                decodeHotListCaches(preferences[Keys.CATEGORIES_CACHE_JSON]).cacheFor(contentType)
            }
            .first()

    override suspend fun setHotListCache(
        contentType: HotContentType,
        payload: HotListCachePayload
    ) {
        context.settingsDataStore.edit { preferences ->
            val caches = decodeHotListCaches(preferences[Keys.CATEGORIES_CACHE_JSON])
                .withCache(contentType, payload)
            preferences[Keys.CATEGORIES_CACHE_JSON] = hotListCachesAdapter.toJson(caches)
        }
    }

    suspend fun setSourceHealth(record: SourceHealthRecord) {
        context.settingsDataStore.edit { preferences ->
            val payload = decodeSourceHealth(preferences[Keys.SOURCE_HEALTH_JSON])
                .withRecord(record)
            preferences[Keys.SOURCE_HEALTH_JSON] = sourceHealthAdapter.toJson(payload)
        }
    }

    suspend fun addSearchHistory(query: String) {
        val cleanQuery = query.cleanSearchQuery()
        if (cleanQuery.isBlank()) return
        context.settingsDataStore.edit { preferences ->
            val current = decodeSearchHistory(preferences[Keys.SEARCH_HISTORY].orEmpty())
            preferences[Keys.SEARCH_HISTORY] = encodeSearchHistory(
                listOf(cleanQuery) + current.filterNot { it.equals(cleanQuery, ignoreCase = true) }
            )
        }
    }

    suspend fun clearSearchHistory() {
        context.settingsDataStore.edit { preferences ->
            preferences.remove(Keys.SEARCH_HISTORY)
        }
    }

    private fun encodeSearchHistory(values: List<String>): String =
        values.asSequence()
            .map { it.cleanSearchQuery() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(MAX_SEARCH_HISTORY)
            .joinToString(SEARCH_HISTORY_SEPARATOR)

    private fun decodeSearchHistory(raw: String): List<String> =
        raw.split(SEARCH_HISTORY_SEPARATOR)
            .map { it.cleanSearchQuery() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

    private fun decodeHotListCaches(raw: String?): HotListCacheCollection {
        return decodeHotListCacheCollection(
            raw = raw,
            collectionAdapter = hotListCachesAdapter,
            legacyAdapter = hotListCacheAdapter
        )
    }

    private fun decodeSourceHealth(raw: String?): SourceHealthPayload =
        raw?.takeIf { it.isNotBlank() }?.let { json ->
            runCatching { sourceHealthAdapter.fromJson(json) }.getOrNull()
        } ?: SourceHealthPayload()

    private fun String.cleanSearchQuery(): String =
        trim().replace(Regex("\\s+"), " ").replace(SEARCH_HISTORY_SEPARATOR, " ")

    private object Keys {
        val ENABLED_SOURCES = stringSetPreferencesKey("enabled_sources")
        val MEDIA_CACHE_MB = intPreferencesKey("media_cache_mb")
        val IMAGE_CACHE_MB = intPreferencesKey("image_cache_mb")
        val HTTP_CACHE_MB = intPreferencesKey("http_cache_mb")
        val WIFI_ONLY_PLAY = booleanPreferencesKey("wifi_only_play")
        val CATEGORIES_CACHE_JSON = stringPreferencesKey("categories_cache_json")
        val SOURCE_HEALTH_JSON = stringPreferencesKey("source_health_json")
        val HOME_CONTENT_KIND = stringPreferencesKey("home_content_kind")
        val SOURCE_LIST_VERSION = intPreferencesKey("source_list_version")
        val SOURCE_MANIFEST_URL = stringPreferencesKey("source_manifest_url")
        val REMOTE_SOURCE_MANIFEST_JSON = stringPreferencesKey("remote_source_manifest_json")
        val REMOTE_SOURCE_MANIFEST_UPDATED_AT = longPreferencesKey("remote_source_manifest_updated_at")
        val INSTALLED_RULES = stringPreferencesKey("installed_rules_json")
        val KNOWN_RULE_IDS = stringSetPreferencesKey("known_rule_ids")
        val RULE_SET_REVISION = longPreferencesKey("rule_set_revision")
        val LOCAL_RULES = stringPreferencesKey("local_rules_json")
        val DISCLAIMER_ACCEPTED = booleanPreferencesKey("disclaimer_accepted")
        val SPEED_PERCENT = intPreferencesKey("playback_speed_percent")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
    }

    companion object {
        const val CURRENT_SOURCE_LIST_VERSION = 2
        const val DEFAULT_MEDIA_CACHE_MB = 500
        const val DEFAULT_IMAGE_CACHE_MB = 200
        const val DEFAULT_HTTP_CACHE_MB = 50
        const val MIN_MEDIA_CACHE_MB = 200
        const val MAX_MEDIA_CACHE_MB = 2000
        const val MIN_IMAGE_CACHE_MB = 100
        const val MAX_IMAGE_CACHE_MB = 500
        const val MIN_HTTP_CACHE_MB = 20
        const val MAX_HTTP_CACHE_MB = 200
        const val BYTES_PER_MB = 1024L * 1024L
        private const val MAX_SEARCH_HISTORY = 12
        private const val SEARCH_HISTORY_SEPARATOR = "\n"

        fun mediaCacheMb(valueMb: Int?): Int =
            (valueMb ?: DEFAULT_MEDIA_CACHE_MB).coerceIn(MIN_MEDIA_CACHE_MB, MAX_MEDIA_CACHE_MB)

        fun imageCacheMb(valueMb: Int?): Int =
            (valueMb ?: DEFAULT_IMAGE_CACHE_MB).coerceIn(MIN_IMAGE_CACHE_MB, MAX_IMAGE_CACHE_MB)

        fun httpCacheMb(valueMb: Int?): Int =
            (valueMb ?: DEFAULT_HTTP_CACHE_MB).coerceIn(MIN_HTTP_CACHE_MB, MAX_HTTP_CACHE_MB)
    }
}
