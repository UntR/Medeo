package com.untr.medeo.data.api

import com.squareup.moshi.Moshi
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class VodClientFactoryTest {
    @Test
    fun listAndDetailPreservePhpFileEndpoint() = runTest {
        val requests = mutableListOf<HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request.url)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"code":1}""".toResponseBody())
                .build()
        }.build()
        val source = VodSource("php", "PHP", "https://example.com/inc/apijson.php", false)
        val api = VodClientFactory(client, Moshi.Builder().build()).get(source)

        api.list(source.baseUrl, wd = "test", pg = 2)
        api.detail(source.baseUrl, ids = "42")

        assertEquals(
            listOf(
                "https://example.com/inc/apijson.php?ac=list&wd=test&pg=2&at=json",
                "https://example.com/inc/apijson.php?ac=detail&ids=42&at=json"
            ),
            requests.map(HttpUrl::toString)
        )
    }
}
