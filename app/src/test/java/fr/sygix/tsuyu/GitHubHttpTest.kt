/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import fr.sygix.tsuyu.discovery.GitHubCatalog
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubHttpTest {
    @Test fun aBodyIsReadUpToItsLimit() {
        assertEquals(20_000, answer(20_000).bytesWithin(20_000)?.size)
        assertNull(answer(20_001).bytesWithin(20_000))
    }

    @Test fun catalogsKeepTheirTotalDeadline() = GitHubCatalog.transport.assertLimits(call = 12_000, connect = 10_000, read = 10_000, retry = false)

    private fun answer(size: Int) = Response.Builder().request(Request.Builder().url("https://api.github.com/").build())
        .protocol(Protocol.HTTP_1_1).code(200).message("").body(ByteArray(size).toResponseBody()).build()
}

internal fun OkHttpClient.assertLimits(call: Int, connect: Int, read: Int, retry: Boolean) {
    assertEquals(call, callTimeoutMillis)
    assertEquals(connect, connectTimeoutMillis)
    assertEquals(read, readTimeoutMillis)
    assertEquals(retry, retryOnConnectionFailure)
    assertEquals(false, followRedirects)
    assertEquals(false, followSslRedirects)
}
