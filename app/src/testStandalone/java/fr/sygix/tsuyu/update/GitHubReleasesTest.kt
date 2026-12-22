/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import fr.sygix.tsuyu.GitHubHttp
import fr.sygix.tsuyu.assertLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubReleasesTest {
    @Test fun aSingleAnonymousRequestReadsTheReleases() {
        val transport = ScriptedTransport(body("[]"))
        assertEquals(Fetch.Found(emptyList()), fetch(transport))
        val request = transport.sent.single()
        assertEquals("https://api.github.com/repos/Sygix/Tsuyu/releases?per_page=30", request.url)
        assertEquals("application/vnd.github+json", request.header("Accept"))
        assertEquals("2022-11-28", request.header("X-GitHub-Api-Version"))
        assertEquals("Tsuyu/0.8.0", request.header("User-Agent"))
        assertNull(request.header("Authorization"))
    }

    @Test fun theBodyIsReadUpToTwoMebibytes() {
        assertEquals(Fetch.Found(emptyList()), fetch(body("[]".padEnd(LIMIT))))
        assertEquals(Fetch.Failed(UpdateCause.UNREADABLE), fetch(body("[]".padEnd(LIMIT + 1))))
    }

    @Test fun aBodyThatIsNotAReleaseListIsUnreadable() {
        for (text in listOf("", "{oops", "{}")) assertEquals(text, Fetch.Failed(UpdateCause.UNREADABLE), fetch(body(text)))
    }

    @Test fun redirectsAndOtherStatusesAreNetworkFailures() {
        for (code in listOf(204, 301, 302, 304, 307, 401, 404, 500, 503)) {
            val transport = ScriptedTransport(Answer(code, headers = mapOf("Location" to "https://api.github.com/moved")), body("[]"))
            assertEquals("$code", Fetch.Failed(UpdateCause.NETWORK), fetch(transport))
            assertEquals("$code", 1, transport.sent.size)
        }
    }

    @Test fun aLimitIsA429OrA403WithoutRemainingQuotaOrWithARetryTime() {
        val inOneHour = Fetch.Limited(NOW + 3_600_000)
        assertEquals(inOneHour, fetch(Answer(429)))
        assertEquals(inOneHour, fetch(Answer(403, headers = mapOf("X-RateLimit-Remaining" to "0"))))
        assertEquals(Fetch.Limited(NOW + 60_000), fetch(Answer(403, headers = mapOf("X-RateLimit-Remaining" to "12", "Retry-After" to "60"))))
        assertEquals(inOneHour, fetch(Answer(403, headers = mapOf("Retry-After" to "soon"))))
        assertEquals(Fetch.Failed(UpdateCause.NETWORK), fetch(Answer(403)))
        assertEquals(Fetch.Failed(UpdateCause.NETWORK), fetch(Answer(403, headers = mapOf("X-RateLimit-Remaining" to "12", "X-RateLimit-Reset" to "5000"))))
    }

    @Test fun theRetryTimeComesFromRetryAfterThenTheResetThenOneHour() {
        for ((headers, retryAt) in listOf(
            mapOf("Retry-After" to "60", "X-RateLimit-Reset" to "5000") to NOW + 60_000,
            mapOf("X-RateLimit-Reset" to "5000") to 5_000_000L,
            mapOf("Retry-After" to "Tue, 22 Dec 2026 10:00:00 GMT", "X-RateLimit-Reset" to "5000") to 5_000_000L,
            mapOf("Retry-After" to "-60", "X-RateLimit-Reset" to "5000") to 5_000_000L,
            mapOf("Retry-After" to "soon", "X-RateLimit-Reset" to "later") to NOW + 3_600_000,
            mapOf("Retry-After" to "-60", "X-RateLimit-Reset" to "-1") to NOW + 3_600_000,
        )) assertEquals("$headers", Fetch.Limited(retryAt), fetch(Answer(429, headers = headers)))
    }

    @Test fun theRetryTimeIsAtMostOneDayAway() {
        val day = 86_400L
        val resetInOneDay = NOW / 1000 + day
        for ((header, seconds) in listOf("Retry-After" to day, "X-RateLimit-Reset" to resetInOneDay)) {
            for (value in listOf(seconds, seconds + 1, Long.MAX_VALUE)) {
                assertEquals("$header: $value", Fetch.Limited(NOW + day * 1000), fetch(Answer(429, headers = mapOf(header to "$value"))))
            }
        }
    }

    @Test fun timeoutsAndDroppedConnectionsAreToldApart() {
        for ((failure, cause) in listOf(SocketTimeoutException() to UpdateCause.TIMEOUT, IOException() to UpdateCause.NETWORK)) {
            assertEquals(Fetch.Failed(cause), fetch(Answer(failure = failure)))
            assertEquals(Fetch.Failed(cause), fetch(Answer(body = FailingBody("[".toByteArray(), failure))))
        }
    }

    @Test fun theCheckHasNoTotalDeadlineOfItsOwn() = GitHubHttp.client.assertLimits(call = 0, connect = 10_000, read = 10_000, retry = true)

    private fun fetch(answer: Answer) = fetch(ScriptedTransport(answer))

    private fun fetch(transport: ScriptedTransport) = GitHubReleases("Tsuyu/0.8.0", { NOW }, transport.client).fetch()

    private fun body(text: String) = Answer(body = text.byteInputStream())

    private companion object {
        const val NOW = 1_000_000L
        const val LIMIT = 2 * 1024 * 1024
    }
}
