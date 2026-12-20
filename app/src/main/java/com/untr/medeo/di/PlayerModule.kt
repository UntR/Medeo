package com.untr.medeo.di

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.untr.medeo.data.diagnostics.DiagnosticLogger
import com.untr.medeo.player.PlayerCacheProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {
    @Provides
    @Singleton
    fun provideMediaDataSourceFactory(
        @MediaOkHttpClient
        client: OkHttpClient,
        cacheProvider: PlayerCacheProvider,
        diagnosticLogger: DiagnosticLogger
    ): DataSource.Factory {
        val upstreamFactory = OkHttpDataSource.Factory(client)
        return CacheDataSource.Factory()
            .setCache(cacheProvider.cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .setEventListener(
                object : CacheDataSource.EventListener {
                    override fun onCachedBytesRead(cacheSizeBytes: Long, cachedBytesRead: Long) {
                        if (!diagnosticLogger.isEnabled) return
                        diagnosticLogger.log(
                            event = "cache_read",
                            fields = mapOf(
                                "cache_size_bytes" to cacheSizeBytes,
                                "cached_bytes_read" to cachedBytesRead
                            )
                        )
                    }

                    override fun onCacheIgnored(reason: Int) {
                        if (!diagnosticLogger.isEnabled) return
                        diagnosticLogger.log(
                            event = "cache_ignored",
                            fields = mapOf("reason" to reason.cacheIgnoreReason())
                        )
                    }
                }
            )
    }
}

@UnstableApi
private fun Int.cacheIgnoreReason(): String = when (this) {
    CacheDataSource.CACHE_IGNORED_REASON_ERROR -> "cache_error"
    CacheDataSource.CACHE_IGNORED_REASON_UNSET_LENGTH -> "unset_length"
    else -> "unknown_$this"
}
