/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal object GitHubHttp {
    val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build()

    fun request(url: String): Request.Builder = Request.Builder().url(url).header("Accept", "application/vnd.github+json")
}

internal fun Response.bytesWithin(limit: Int): ByteArray? {
    val source = body.source()
    return if (source.request(limit + 1L)) null else source.readByteArray()
}

internal val Response.rateLimited
    get() = code == 429 || code == 403 && (header("X-RateLimit-Remaining") == "0" || header("Retry-After") != null)
