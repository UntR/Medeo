package com.untr.medeo.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.untr.medeo.data.api.SourceCatalog
import com.untr.medeo.data.api.VodSource
import com.untr.medeo.data.diagnostics.DiagnosticLogger
import com.untr.medeo.data.diagnostics.DiagnosticLogStatus
import com.untr.medeo.data.local.AppThemeMode
import com.untr.medeo.data.local.AppSettings
import com.untr.medeo.data.local.SettingsStore
import com.untr.medeo.data.local.SourceHealthRecord
import com.untr.medeo.data.repo.CacheManager
import com.untr.medeo.data.repo.CacheUsage
import com.untr.medeo.data.repo.RuleDownloadException
import com.untr.medeo.data.repo.RuleUpdatePreview
import com.untr.medeo.data.repo.RuleUpdateRepository
import com.untr.medeo.BuildConfig
import com.untr.medeo.data.repo.AppRelease
import com.untr.medeo.data.repo.AppUpdateRepository
import com.untr.medeo.data.repo.isNewerStableRelease
import android.content.ContentResolver
import android.net.Uri
import com.untr.medeo.data.rule.RuleSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source
import com.untr.medeo.data.repo.SourceHealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class SettingsUiState(
    val loading: Boolean = true,
    val settings: AppSettings? = null,
    val sources: List<VodSource> = emptyList(),
    val sourceManifestUrlDraft: String = "",
    val cacheUsage: CacheUsage? = null,
    val refreshingSources: Boolean = false,
    val ruleUpdatePreview: RuleUpdatePreview? = null,
    val ruleUpdateMessage: String? = null,
    val checkingAppUpdate: Boolean = false,
    val appUpdateMessage: String? = null,
    val availableRelease: AppRelease? = null,
    val localRuleImport: RuleSource? = null,
    val sourceHealth: Map<String, SourceHealthRecord> = emptyMap(),
    val batch: RuleBatch? = null,
    val undo: AppSettings? = null,
    val savingBatch: Boolean = false,
    val testingSourceIds: Set<String> = emptySet(),
    val sourceHealthMessage: String? = null,
    val clearingCache: Boolean = false,
    val diagnosticLogStatus: DiagnosticLogStatus = DiagnosticLogStatus(),
    val diagnosticMessage: String? = null,
    val message: String? = null
)

@UnstableApi
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val cacheManager: CacheManager,
    private val sourceCatalog: SourceCatalog,
    private val ruleUpdateRepository: RuleUpdateRepository,
    private val sourceHealthRepository: SourceHealthRepository,
    private val appUpdateRepository: AppUpdateRepository,
    private val diagnosticLogger: DiagnosticLogger
) : ViewModel() {
    internal var uiState by mutableStateOf(SettingsUiState())
        private set
    private var batchJob: kotlinx.coroutines.Job? = null
    private var sourceManifestUrlDirty = false
    private var localImportJson: String? = null

    init {
        viewModelScope.launch {
            settingsStore.ensureSourceListVersion()
            settingsStore.settings.collect { settings ->
                val sourceManifestUrlDraft = if (sourceManifestUrlDirty) {
                    uiState.sourceManifestUrlDraft
                } else {
                    settings.sourceManifestUrl
                }
                uiState = uiState.copy(
                    loading = false,
                    settings = settings,
                    sourceManifestUrlDraft = sourceManifestUrlDraft
                )
            }
        }
        viewModelScope.launch {
            sourceCatalog.sources.collect { sources ->
                if (uiState.sources != sources) {
                    batchJob?.cancel()
                    uiState = uiState.copy(sources = sources, batch = null, undo = null)
                }
            }
        }
        viewModelScope.launch {
            settingsStore.sourceHealth.collect { sourceHealth ->
                uiState = uiState.copy(sourceHealth = sourceHealth)
            }
        }
        viewModelScope.launch {
            diagnosticLogger.status.collect { status ->
                uiState = uiState.copy(diagnosticLogStatus = status)
            }
        }
    }

    fun setSourceEnabled(sourceId: String, enabled: Boolean) {
        if (uiState.savingBatch) return
        uiState = uiState.copy(undo = null)
        viewModelScope.launch {
            settingsStore.setSourceEnabled(sourceId, enabled)
        }
    }

    fun showUpdateMessage(message: String) {
        uiState = uiState.copy(appUpdateMessage = message)
    }

    fun checkAppUpdate() {
        if (uiState.checkingAppUpdate) return
        uiState = uiState.copy(checkingAppUpdate = true, appUpdateMessage = null, availableRelease = null)
        viewModelScope.launch {
            try {
                val release = appUpdateRepository.latestRelease()
                val newer = isNewerStableRelease(BuildConfig.VERSION_NAME, release.tag)
                uiState = uiState.copy(
                    availableRelease = release.takeIf { newer },
                    appUpdateMessage = if (newer) "发现新版本" else "当前已是最新版本"
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = when (error) {
                    is SSLHandshakeException -> "无法验证 GitHub 的连接证书，请检查手机的日期和时间后重试"
                    is IOException, is IllegalArgumentException -> error.message
                    else -> null
                }
                uiState = uiState.copy(appUpdateMessage = message ?: "检查更新失败，请稍后重试")
            } finally {
                uiState = uiState.copy(checkingAppUpdate = false)
            }
        }
    }

    fun cancelBatch() {
        batchJob?.cancel()
        uiState = uiState.copy(batch = null, sourceHealthMessage = "已取消，未修改开关")
    }

    fun testAll(retry: Boolean = false) {
        if (uiState.testingSourceIds.isNotEmpty() || uiState.savingBatch || uiState.sources.isEmpty()) return
        val sources = uiState.sources
        val previous = uiState.batch
        val targets = if (retry && previous != null) sources.filter { it.id in previous.failed } else sources
        val retained = if (retry && previous != null) previous.results - previous.failed else emptyMap()
        uiState = uiState.copy(batch = RuleBatch(sources.size, retained),
            testingSourceIds = targets.map { it.id }.toSet(), sourceHealthMessage = null)
        batchJob = viewModelScope.launch {
            try {
                testInBatches(targets) { source ->
                    val record = sourceHealthRepository.test(source)
                    val batch = uiState.batch ?: return@testInBatches
                    uiState = uiState.copy(
                        batch = batch.copy(results = batch.results + (source.id to record.status)),
                        testingSourceIds = uiState.testingSourceIds - source.id
                    )
                }
            } catch (error: IOException) {
                uiState = uiState.copy(batch = null, sourceHealthMessage = "测试结果保存失败，未修改开关")
            } finally {
                uiState = uiState.copy(testingSourceIds = emptySet())
            }
        }
    }

    fun applyBatch(closeOnly: Boolean = false, undo: Boolean = false) {
        val settings = uiState.settings ?: return
        if (uiState.savingBatch || uiState.testingSourceIds.isNotEmpty()) return
        val target = if (undo) uiState.undo?.enabledSourceIds else
            uiState.batch?.target(settings.enabledSourceIds, closeOnly)
        if (target == null || target == settings.enabledSourceIds) return
        uiState = uiState.copy(savingBatch = true)
        viewModelScope.launch {
            try {
                val applied = settingsStore.replaceEnabledSources(settings, target)
                uiState = uiState.copy(
                    undo = if (applied && !undo) settings else null,
                    sourceHealthMessage = when {
                        !applied -> "规则已变化，请重新测试"
                        undo -> "已撤销"
                        else -> "已应用测试结果"
                    }
                )
            } catch (error: IOException) {
                uiState = uiState.copy(sourceHealthMessage = "保存失败，请重试")
            } finally {
                uiState = uiState.copy(savingBatch = false)
            }
        }
    }

    fun testSource(source: VodSource) {
        if (source.id in uiState.testingSourceIds || uiState.batch?.running == true) return
        uiState = uiState.copy(
            batch = null,
            testingSourceIds = uiState.testingSourceIds + source.id,
            sourceHealthMessage = null
        )
        viewModelScope.launch {
            runCatching { sourceHealthRepository.test(source) }
                .onSuccess { record ->
                    uiState = uiState.copy(
                        sourceHealth = uiState.sourceHealth + (source.id to record)
                    )
                }
                .onFailure {
                    uiState = uiState.copy(sourceHealthMessage = "数据源测试失败，请稍后重试")
                }
            uiState = uiState.copy(
                testingSourceIds = uiState.testingSourceIds - source.id
            )
        }
    }

    fun setWifiOnlyPlay(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setWifiOnlyPlay(enabled)
        }
    }

    fun setMediaCacheMb(valueMb: Int) {
        viewModelScope.launch {
            settingsStore.setMediaCacheMb(valueMb)
        }
    }

    fun setImageCacheMb(valueMb: Int) {
        viewModelScope.launch {
            settingsStore.setImageCacheMb(valueMb)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsStore.setThemeMode(mode)
        }
    }

    fun setSourceManifestUrlDraft(url: String) {
        sourceManifestUrlDirty = true
        uiState = uiState.copy(sourceManifestUrlDraft = url, ruleUpdatePreview = null, ruleUpdateMessage = null)
    }

    fun saveSourceManifestUrl() {
        runRuleAction {
            val url = uiState.sourceManifestUrlDraft.trim()
            settingsStore.setSourceManifestUrl(url)
            sourceManifestUrlDirty = false
            uiState = uiState.copy(
                sourceManifestUrlDraft = url,
                ruleUpdateMessage = if (url.isBlank()) "规则仓库地址已清空" else "规则仓库地址已保存"
            )
        }
    }

    fun checkRuleUpdates() {
        runRuleAction {
            val preview = ruleUpdateRepository.preview(uiState.sourceManifestUrlDraft)
            uiState = uiState.copy(ruleUpdatePreview = preview)
        }
    }

    fun dismissRuleUpdate() {
        uiState = uiState.copy(ruleUpdatePreview = null)
    }

    fun applyRuleUpdate() {
        val preview = uiState.ruleUpdatePreview ?: return
        runRuleAction {
            val count = ruleUpdateRepository.apply(preview)
            sourceManifestUrlDirty = false
            uiState = uiState.copy(
                sourceManifestUrlDraft = preview.url.toString(),
                ruleUpdateMessage = "已安装 $count 条远端规则"
            )
        }
    }

    fun clearRemoteSources() {
        runRuleAction {
            ruleUpdateRepository.clearRemoteSources()
            uiState = uiState.copy(ruleUpdateMessage = "远端规则已清除")
        }
    }

    fun importRule(resolver: ContentResolver, uri: Uri) {
        runRuleAction {
            val json = withContext(Dispatchers.IO) {
                requireNotNull(resolver.openInputStream(uri)) { "无法读取规则文件" }.source().buffer().use {
                    require(!it.request(16 * 1024L + 1)) { "规则不能超过 16 KiB" }
                    it.readUtf8()
                }
            }
            val rule = ruleUpdateRepository.validateImport(json)
            localImportJson = json
            uiState = uiState.copy(localRuleImport = rule)
        }
    }

    fun dismissLocalImport() {
        localImportJson = null
        uiState = uiState.copy(localRuleImport = null)
    }

    fun confirmLocalImport() {
        val json = localImportJson ?: return
        dismissLocalImport()
        runRuleAction {
            ruleUpdateRepository.importRule(json)
            uiState = uiState.copy(ruleUpdateMessage = "本地规则已导入")
        }
    }

    fun exportRule(source: VodSource, resolver: ContentResolver, uri: Uri) {
        runRuleAction {
            val json = ruleUpdateRepository.exportRule(source)
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri, "wt")) { "无法写入规则文件" }
                    .bufferedWriter().use { it.write(json) }
            }
            uiState = uiState.copy(ruleUpdateMessage = "规则已导出")
        }
    }

    fun removeLocalRule(sourceId: String) {
        runRuleAction {
            ruleUpdateRepository.removeLocalRule(sourceId)
            uiState = uiState.copy(ruleUpdateMessage = "已删除本地覆盖")
        }
    }

    private fun runRuleAction(action: suspend () -> Unit) {
        if (uiState.refreshingSources) return
        uiState = uiState.copy(refreshingSources = true, ruleUpdatePreview = null, ruleUpdateMessage = null)
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = when (error) {
                    is IllegalArgumentException, is RuleDownloadException -> error.message
                    else -> null
                }
                uiState = uiState.copy(ruleUpdateMessage = message ?: "规则读取失败，请检查地址、网络和 JSON 格式")
            } finally {
                uiState = uiState.copy(refreshingSources = false)
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            uiState = uiState.copy(clearingCache = true, message = null)
            runCatching { cacheManager.clearAll() }
                .onSuccess {
                    val usage = runCatching { cacheManager.usage() }.getOrNull()
                    uiState = uiState.copy(
                        clearingCache = false,
                        cacheUsage = usage,
                        message = "缓存已清空"
                    )
                }
                .onFailure { error ->
                    uiState = uiState.copy(
                        clearingCache = false,
                        message = "清空失败: ${error.message ?: error::class.java.simpleName}"
                    )
                }
        }
    }

    fun setDiagnosticLogging(enabled: Boolean) {
        if (enabled) {
            diagnosticLogger.start()
        } else {
            diagnosticLogger.stop()
        }
        uiState = uiState.copy(
            diagnosticMessage = if (enabled) "诊断日志已开启" else "诊断日志已关闭"
        )
    }

    fun exportDiagnosticLog(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val file = diagnosticLogger.export()
            if (file == null) {
                uiState = uiState.copy(diagnosticMessage = "没有可导出的诊断日志")
            } else {
                uiState = uiState.copy(diagnosticMessage = null)
                onReady(file)
            }
        }
    }

    fun clearDiagnosticLog() {
        viewModelScope.launch {
            diagnosticLogger.stop()
            diagnosticLogger.clear()
            uiState = uiState.copy(diagnosticMessage = "诊断日志已关闭并清除")
        }
    }

    fun refreshCacheUsage() {
        viewModelScope.launch {
            runCatching { cacheManager.usage() }
                .onSuccess { usage ->
                    uiState = uiState.copy(cacheUsage = usage)
                }
        }
    }
}
