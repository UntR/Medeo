package com.untr.medeo.data.api

import com.untr.medeo.data.api.dto.VodListResponse
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url

interface VodApi {
    @GET
    suspend fun list(
        @Url endpoint: String,
        @Query("ac") ac: String = "list",
        @Query("wd") wd: String? = null,
        @Query("pg") pg: Int = 1,
        @Query("t") typeId: Int? = null,
        @Query("h") hours: Int? = null,
        @Query("at") at: String = "json",
        @retrofit2.http.Header("Cache-Control") cacheControl: String? = null
    ): VodListResponse

    @GET
    suspend fun detail(
        @Url endpoint: String,
        @Query("ac") ac: String = "detail",
        @Query("ids") ids: String,
        @Query("at") at: String = "json"
    ): VodListResponse
}
