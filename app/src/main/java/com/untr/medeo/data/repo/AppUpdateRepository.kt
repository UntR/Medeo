package com.untr.medeo.data.repo

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.untr.medeo.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

const val MEDEO_PROJECT_URL = "https://github.com/UntR/Medeo"

@JsonClass(generateAdapter = true)
data class AppRelease(
    @Json(name = "tag_name") val tag: String,
    @Json(name = "html_url") val url: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false
)

@Singleton
class AppUpdateRepository @Inject constructor(moshi: Moshi) {
    private val adapter = moshi.adapter(AppRelease::class.java)
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    suspend fun latestRelease(): AppRelease = withContext(Dispatchers.IO) {
        try {
            fetchApiRelease()
        } catch (_: IOException) {
            fetchLatestReleasePage()
        }
    }

    private fun fetchApiRelease(): AppRelease {
        val request = Request.Builder()
            .url("https://api.github.com/repos/UntR/Medeo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Medeo/${BuildConfig.VERSION_NAME}")
            .header("Cache-Control", "no-cache")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(when (response.code) {
                    404 -> "尚无公开的正式版本"
                    403, 429 -> "更新请求过于频繁，请稍后重试"
                    else -> "检查更新失败（HTTP ${response.code}）"
                })
            }
            val source = response.body?.source() ?: throw IOException("更新响应为空")
            if (source.request(512 * 1024L + 1)) throw IOException("更新响应过大")
            val release = adapter.fromJson(source.readUtf8()) ?: throw IOException("更新信息为空")
            require(!release.draft && !release.prerelease &&
                release.url.startsWith("$MEDEO_PROJECT_URL/releases/tag/")
            ) { "版本信息无效" }
            release
        }
    }

    private fun fetchLatestReleasePage(): AppRelease {
        val request = Request.Builder().url("$MEDEO_PROJECT_URL/releases/latest").head().build()
        return client.newCall(request).execute().use { response ->
            val url = response.request.url
            if (!response.isSuccessful || !url.toString().startsWith("$MEDEO_PROJECT_URL/releases/tag/")) {
                throw IOException("无法获取正式版本，请稍后重试")
            }
            val tag = url.pathSegments.last()
            require('-' !in tag) { "版本信息无效" }
            isNewerStableRelease(BuildConfig.VERSION_NAME, tag)
            AppRelease(tag, url.toString())
        }
    }
}

internal fun isNewerStableRelease(current: String, remote: String): Boolean {
    fun version(value: String): List<Long> {
        val clean = value.trim().removePrefix("v").removePrefix("V").substringBefore('+').substringBefore('-')
        val parts = clean.split('.')
        require(parts.size in 2..4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) }) { "无法识别版本号" }
        return parts.map { requireNotNull(it.toLongOrNull()) { "无法识别版本号" } }
    }
    val local = version(current)
    val latest = version(remote)
    for (index in 0 until maxOf(local.size, latest.size)) {
        val a = local.getOrElse(index) { 0 }
        val b = latest.getOrElse(index) { 0 }
        if (a != b) return b > a
    }
    return '-' in current.substringBefore('+') && '-' !in remote.substringBefore('+')
}
