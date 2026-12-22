/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.assertLimits
import okhttp3.HttpUrl
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateDownloadTest {
    @get:Rule val folder = TemporaryFolder()
    private val content = ByteArray(200_000) { it.toByte() }
    private val release = Release("v0.9.0", "0.9.0", 900_099, false, ORIGIN, content.size.toLong(), "", "https://github.com/Sygix/Tsuyu/releases/tag/v0.9.0")
    private lateinit var target: File

    @Before fun stage() { target = folder.newFile() }

    @Test fun theBodyIsWrittenToTheTarget() {
        val transport = ScriptedTransport(ok())
        assertNull(download(transport))
        assertArrayEquals(content, target.readBytes())
        assertEquals(ORIGIN, transport.sent.single().url)
        assertEquals("application/octet-stream", transport.sent.single().header("Accept"))
        assertEquals("Tsuyu/0.8.0", transport.sent.single().header("User-Agent"))
    }

    @Test fun aBodyShorterThanAnnouncedIsLeftToTheVerification() {
        assertNull(download(ScriptedTransport(Answer(body = content.copyOf(10).inputStream()))))
        assertEquals(10, target.length())
    }

    @Test fun fourRedirectsAreFollowedAcrossHosts() {
        val transport = ScriptedTransport(redirect("/moved"), redirect("next?a=b%2Fc"), redirect("//example.org/path"), redirect(SIGNED), ok())
        assertNull(download(transport))
        assertArrayEquals(content, target.readBytes())
        assertEquals(
            listOf(ORIGIN, "https://github.com/moved", "https://github.com/next?a=b%2Fc", "https://example.org/path", SIGNED),
            transport.sent.map { it.url },
        )
    }

    @Test fun aFifthRedirectIsRefused() {
        val transport = ScriptedTransport(*Array(5) { redirect("/$it") }, ok())
        assertEquals(UpdateCause.NETWORK, download(transport))
        assertEquals(5, transport.sent.size)
    }

    @Test fun aRedirectWithoutAUsableHttpsAddressIsRefused() {
        for (location in listOf("http://github.com/tsuyu.apk", "ftp://github.com/tsuyu.apk", "unknown://github.com/tsuyu.apk", "https://github.com:port/", null)) {
            val transport = ScriptedTransport(redirect(location), ok())
            assertEquals("$location", UpdateCause.NETWORK, download(transport))
            assertEquals("$location", 1, transport.sent.size)
        }
    }

    @Test fun anAddressThatIsNotHttpsIsNeverRequested() {
        val transport = ScriptedTransport(ok())
        assertEquals(UpdateCause.NETWORK, download(transport, release.copy(apk = "http://github.com/tsuyu.apk")))
        assertTrue(transport.sent.isEmpty())
    }

    @Test fun aBodyOverTheAnnouncedSizeStopsTheDownload() {
        assertEquals(UpdateCause.SIZE, download(ScriptedTransport(ok()), release.copy(size = content.size - 1L)))
        assertTrue(target.length() < content.size)
    }

    @Test fun aWithdrawalBeforeTheRequestSendsNothing() {
        val transport = ScriptedTransport(ok())
        assertEquals(UpdateCause.WITHDRAWN, download(transport) { true })
        assertTrue(transport.sent.isEmpty())
    }

    @Test fun aWithdrawalStopsBeforeTheNextRedirectOrTheBody() {
        for (answer in listOf<(() -> Unit) -> Answer>(
            { Answer(302, headers = mapOf("Location" to "/moved"), onSent = it) },
            { Answer(body = content.inputStream(), onSent = it) },
        )) {
            var withdrawn = false
            val transport = ScriptedTransport(answer { withdrawn = true }, ok())
            assertEquals(UpdateCause.WITHDRAWN, download(transport) { withdrawn })
            assertEquals(1, transport.sent.size)
            assertEquals(0, target.length())
        }
    }

    @Test fun aWithdrawalDuringTheBodyStopsTheDownload() {
        var withdrawn = false
        val body = object : FilterInputStream(content.inputStream()) {
            override fun read(buffer: ByteArray, offset: Int, length: Int) = super.read(buffer, offset, length).also { withdrawn = true }
        }
        assertEquals(UpdateCause.WITHDRAWN, download(ScriptedTransport(Answer(body = body))) { withdrawn })
        assertTrue(target.length() in 1 until content.size)
    }

    @Test fun aTimeoutOrADroppedConnectionDeletesTheFile() {
        for ((failure, cause) in listOf(SocketTimeoutException() to UpdateCause.TIMEOUT, IOException() to UpdateCause.NETWORK)) {
            for (answer in listOf(Answer(failure = failure), Answer(body = FailingBody(content.copyOf(10), failure)))) {
                target.writeText("partial")
                assertEquals(cause, download(ScriptedTransport(answer)))
                assertFalse(target.exists())
            }
        }
    }

    @Test fun anyOtherStatusIsANetworkFailure() {
        for (code in listOf(206, 403, 404, 429, 500, 503)) {
            assertEquals("$code", UpdateCause.NETWORK, download(ScriptedTransport(Answer(code, content.inputStream()))))
            assertEquals(0, target.length())
        }
    }

    @Test fun verificationChecksTheSizeThenTheDigestThenThePackage() {
        target.writeText("abc")
        val exact = release.copy(size = 3, sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        val files = files(ScriptedTransport())
        assertEquals(UpdateCause.SIZE, files.verify(exact.copy(size = 4), target, 0))
        assertEquals(UpdateCause.DIGEST, files.verify(exact.copy(sha256 = exact.sha256.replace("0015ad", "0015ae")), target, 0))
        assertEquals(UpdateCause.PACKAGE, files.verify(exact, target, 0))
    }

    @Test fun aRealConnectionThatStallsOrClosesEarlyDeletesTheFile() {
        assertEquals(UpdateCause.TIMEOUT, downloadFromSocket(readTimeout = 500) { it.getInputStream().read() })
        assertFalse(target.exists())
        assertEquals(UpdateCause.NETWORK, downloadFromSocket(readTimeout = 15_000) { })
        assertFalse(target.exists())
    }

    @Test fun theDownloadHasNoTotalDeadlineOfItsOwn() = AndroidUpdateFiles.transport.assertLimits(call = 0, connect = 10_000, read = 15_000, retry = true)

    private fun files(transport: ScriptedTransport) = AndroidUpdateFiles(ApplicationProvider.getApplicationContext<Context>(), "Tsuyu/0.8.0", transport.client)

    private fun download(transport: ScriptedTransport, release: Release = this.release, cancelled: () -> Boolean = { false }) =
        files(transport).download(release, target, cancelled)

    private fun downloadFromSocket(readTimeout: Long, beforeClosing: (Socket) -> Unit): UpdateCause? = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
        thread(isDaemon = true) {
            server.accept().use { peer ->
                peer.getInputStream().bufferedReader().lineSequence().first { it.isEmpty() }
                peer.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${content.size}\r\n\r\npartial".toByteArray())
                beforeClosing(peer)
            }
        }
        val address = HttpUrl.Builder().scheme("http").host(server.inetAddress.hostAddress!!).port(server.localPort).build()
        val client = AndroidUpdateFiles.transport.newBuilder().readTimeout(readTimeout, TimeUnit.MILLISECONDS)
            .addInterceptor { it.proceed(it.request().newBuilder().url(address).build()) }.build()
        AndroidUpdateFiles(ApplicationProvider.getApplicationContext<Context>(), "Tsuyu/0.8.0", client).download(release, target) { false }
    }

    private fun ok() = Answer(body = content.inputStream())

    private fun redirect(location: String?) = Answer(302, headers = listOfNotNull(location?.let { "Location" to it }).toMap())

    private companion object {
        const val ORIGIN = "https://github.com/Sygix/Tsuyu/releases/download/v0.9.0/tsuyu-0.9.0-standalone.apk"
        const val SIGNED = "https://release-assets.githubusercontent.com/github-production-release-asset/1/a-b?sp=r&sv=2018-11-09&se=2026-12-22T10%3A00%3A00Z&rscd=attachment%3B+filename%3Dtsuyu.apk&sig=a%2Bb%2Fc%3D&jwt=e30.e30.x_-y&response-content-type=application%2Fvnd.android.package-archive"
    }
}
