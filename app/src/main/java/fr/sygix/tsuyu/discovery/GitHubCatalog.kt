/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class CatalogDocument(val text: String, val apps: List<CatalogApp>)
internal fun interface CatalogReader {
    suspend fun fetch(repository: CatalogRepository): CatalogDocument
}

internal class GitHubCatalog(
    private val client: Call.Factory = transport,
    private val timeoutMs: Long = 12_000,
) : CatalogReader {
    override suspend fun fetch(repository: CatalogRepository): CatalogDocument =
        withTimeoutOrNull(timeoutMs) {
            val request = Request.Builder()
                .url("https://api.github.com/repos/${repository.id}/contents/apps.json")
                .header("Accept", "application/vnd.github+json")
                .build()
            suspendCancellableCoroutine { continuation ->
                val call = client.newCall(request)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resumeWithException(e.asCatalogFailure())
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val document = try {
                            response.use(::read)
                        } catch (failure: IOException) {
                            continuation.resumeWithException(failure.asCatalogFailure())
                            return
                        } catch (failure: CatalogException) {
                            continuation.resumeWithException(failure)
                            return
                        }
                        continuation.resume(document)
                    }
                })
            }
        } ?: throw CatalogException(CatalogProblem.TIMEOUT)

    private fun read(response: Response): CatalogDocument {
        when (response.code) {
            200 -> Unit
            429 -> throw CatalogException(CatalogProblem.RATE_LIMIT)
            403 -> throw CatalogException(
                if (response.header("X-RateLimit-Remaining") == "0" || response.header("Retry-After") != null)
                    CatalogProblem.RATE_LIMIT else CatalogProblem.NOT_PUBLIC,
            )
            401, 404 -> throw CatalogException(CatalogProblem.NOT_PUBLIC)
            in 500..599 -> throw CatalogException(CatalogProblem.NETWORK)
            else -> throw CatalogException(CatalogProblem.RESPONSE)
        }
        val source = response.body.source()
        if (source.request(CatalogFeed.maxEnvelopeBytes.toLong() + 1)) invalidResponse()
        val envelope = CatalogFeed.decode(source.readByteArray(), CatalogProblem.RESPONSE)
        val file = CatalogFeed.jsonObject(envelope, CatalogProblem.RESPONSE)
        if (file["type"] != JsonPrimitive("file") || file["encoding"] != JsonPrimitive("base64") ||
            file.containsKey("submodule_git_url")
        ) invalidResponse()
        val encoded = (file["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: invalidResponse()
        val bytes = try {
            java.util.Base64.getDecoder().decode(encoded.replace("\n", "").replace("\r", ""))
        } catch (_: IllegalArgumentException) {
            invalidResponse()
        }
        if (bytes.size > CatalogFeed.maxFeedBytes) invalidResponse()
        val text = CatalogFeed.decode(bytes, CatalogProblem.FEED)
        return CatalogDocument(text, CatalogFeed.parse(text))
    }

    private fun IOException.asCatalogFailure() =
        CatalogException(if (this is InterruptedIOException) CatalogProblem.TIMEOUT else CatalogProblem.NETWORK, this)

    private fun invalidResponse(): Nothing = throw CatalogException(CatalogProblem.RESPONSE)

    private companion object {
        val transport = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }
}
