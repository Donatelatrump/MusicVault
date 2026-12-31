package com.musicvault.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Process-wide OkHttp connection pools and dispatchers. Derived clients built
 * with [builder] keep sharing the same pool/threads, so short-lived callers do
 * not create a new pool (and idle threads) on every request or download.
 */
object NetworkClients {
    val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val short: OkHttpClient by lazy {
        base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .writeTimeout(7, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val long: OkHttpClient by lazy {
        base.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun builder(): OkHttpClient.Builder = base.newBuilder()

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        client: OkHttpClient = base,
        errorLabel: String = "HTTP"
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (name, value) -> builder.header(name, value) }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val body = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                throw IllegalStateException(
                    "$errorLabel ${response.code}" + if (body.isNotBlank()) ": ${body.take(240)}" else ""
                )
            }
            response.body?.string().orEmpty()
        }
    }
}
