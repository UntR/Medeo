package com.untr.medeo.data.api

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VodSource(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultEnabled: Boolean,
    val needsHttpsBypass: Boolean = false,
    val ruleVersion: String? = null,
    val isRemote: Boolean = false,
    val isLocal: Boolean = false
)
