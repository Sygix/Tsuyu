/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.InterruptedIOException
import java.util.Base64

internal class GitHubCatalogTest {
    private val source = CatalogRepository.parse("sample/list")!!

    @Test fun acceptsOnlyPlainRepositoryIdentifiers() {
        assertEquals(source, CatalogRepository.parse("  https://GitHub.com/Sample/List  "))
        for (invalid in listOf(
            "http://github.com/sample/list", "https://github.com:443/sample/list",
            "https://user@github.com/sample/list", "https://github.com.evil.example/sample/list",
            "https://github.com/sample/list?ref=dev", "sample/list#dev", "sample/list/tree/main",
            "sample/%2e%2e", "sample/..", "sample/list/", "sample/list\nother/list", "sample/LinK",
        )) assertNull(invalid, CatalogRepository.parse(invalid))
    }

    @Test fun readsInlineFileWithoutCredentialsOrRepositoryDataInHeaders() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://api.github.com/repos/sample/list/contents/apps.json", request.url.toString())
            assertNull(request.header("Authorization"))
            assertEquals(setOf("Accept"), request.headers.names())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(envelope(feed("HTTPS://EXAMPLE.ORG:443/folder/../project")).toResponseBody()).build()
        }.build()
        val document = GitHubCatalog(client).fetch(source)
        assertEquals("https://example.org/project", document.apps.single().page.toString())
        assertEquals("example.org", document.apps.single().domain)
    }

    @Test fun separatesMissingRateLimitedTimedOutAndInvalidResponses() = runBlocking {
        assertProblem(CatalogProblem.NOT_PUBLIC, response(404, ""))
        assertProblem(CatalogProblem.RATE_LIMIT, response(429, ""))
        assertProblem(CatalogProblem.RATE_LIMIT, response(403, "", "X-RateLimit-Remaining" to "0"))
        assertProblem(CatalogProblem.NETWORK, response(503, ""))
        assertProblem(CatalogProblem.RESPONSE, response(301, "", "Location" to "https://example.org/"))
        assertProblem(CatalogProblem.RESPONSE, response(200, "[]"))
        assertProblem(CatalogProblem.RESPONSE, response(200, envelope(empty, type = "dir")))
        assertProblem(CatalogProblem.RESPONSE, response(200, envelope(empty, encoding = "none")))
        assertProblem(CatalogProblem.RESPONSE, response(200, envelope(empty, submodule = true)))
        assertProblem(CatalogProblem.RESPONSE, response(200, """{"type":"file","encoding":"base64","content":"%%%"}"""))
        assertProblem(CatalogProblem.RESPONSE, response(200, " ".repeat(CatalogFeed.maxEnvelopeBytes + 1)))
        assertProblem(CatalogProblem.RESPONSE, response(200, envelope(" ".repeat(CatalogFeed.maxFeedBytes + 1))))
        val timeout = GitHubCatalog(OkHttpClient.Builder().addInterceptor { throw InterruptedIOException() }.build())
        assertProblem(CatalogProblem.TIMEOUT, timeout)
    }

    @Test fun validatesTheEntireFeedBeforeAcceptingAnyEntry() = runBlocking {
        assertTrue(response(200, envelope(empty)).fetch(source).apps.isEmpty())
        for (url in listOf("http://example.org/a", "https://user@example.org", "https://example.org/thing%2eapk",
            "https://example.org/release.APK;download/extra", "https://example.org/release.ap%E2%84%AA%C2%A0",
            "https://example.org:0/", "https://example.org:65536/",
            "https://example.org:/", "https://example.org\\@example.net", "https://localhost/",
        )) assertProblem(CatalogProblem.FEED, response(200, envelope(feed(url))))
        for (invalid in listOf(
            empty.replace("1", "2"), empty.replace("1", "\"1\""), empty + "{}",
            feed().replace("org.example.app", "invalid-package"), feed().replace("Example", " "),
            feed().replace("Example", "\\u202Eexample"), feed().replace("Example", "x".repeat(81)),
            feed().replace("Example", "x\\nnext"), feed().replace("An app for Android TV", "x".repeat(261)),
            """{"schemaVersion":1,"apps":[${List(201) { "{}" }.joinToString(",")}]}""",
            """{"schemaVersion":1,"apps":[$record,$record]}""",
        )) assertProblem(CatalogProblem.FEED, response(200, envelope(invalid)))
    }

    @Test fun readsKnownCategoriesAndRejectsUnsupportedFeeds() = runBlocking {
        val other = record.replace("org.example.app", "org.example.other").replace("\"tools\"", "\"personalization\"")
        val text = """{"schemaVersion":1,"apps":[$record,$other]}"""
        val fetched = response(200, envelope(text)).fetch(source)
        assertEquals(listOf(CatalogCategory.TOOLS, CatalogCategory.PERSONALIZATION), fetched.apps.map { it.category })
        assertEquals(fetched.apps, CatalogFeed.parse(fetched.text))
        val missing = other.replace(",\"category\":\"personalization\"", "")
        val invalidEntries = listOf(missing) + listOf("\"games\"", "[]", "true", "null").map {
            other.replace("\"personalization\"", it)
        }
        for (invalid in invalidEntries) {
            assertProblem(CatalogProblem.FEED, response(200, envelope("""{"schemaVersion":1,"apps":[$record,$invalid]}""")))
        }
    }

    private suspend fun assertProblem(expected: CatalogProblem, reader: GitHubCatalog) {
        val failure = runCatching { reader.fetch(source) }.exceptionOrNull() as? CatalogException
        assertEquals(expected, failure?.problem)
    }

    private fun response(code: Int, body: String, header: Pair<String, String>? = null): GitHubCatalog =
        GitHubCatalog(OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("response")
                .apply { header?.let { header(it.first, it.second) } }
                .body(body.toResponseBody()).build()
        }.build())

    private fun envelope(text: String, type: String = "file", encoding: String = "base64", submodule: Boolean = false) =
        buildJsonObject {
            put("type", type)
            put("encoding", encoding)
            put("content", Base64.getMimeEncoder(60, byteArrayOf(10)).encodeToString(text.toByteArray()))
            if (submodule) put("submodule_git_url", "https://github.com/sample/other")
        }.toString()

    private fun feed(url: String = "https://example.org/project") =
        """{"schemaVersion":1,"apps":[${record.replace("https://example.org/project", url)}]}"""

    private companion object {
        const val empty = """{"schemaVersion":1,"apps":[]}"""
        const val record = """{"packageName":"org.example.app","name":"Example","summary":"An app for Android TV","url":"https://example.org/project","category":"tools"}"""
    }
}
