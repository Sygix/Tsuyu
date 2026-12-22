/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.net.Credentials
import android.net.LocalSocket
import android.net.LocalSocketAddress
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerHandoffTest {
    private val token = "a".repeat(32)
    private val next = "c".repeat(32)
    private val published = mutableListOf<String>()
    private val args = ServerArgs.parse(arrayOf("apk", token, "b".repeat(32), "0"))

    private class Peer(
        received: ByteArray,
        private val uid: Int = SHELL_UID,
        private val input: InputStream = ByteArrayInputStream(received),
        private val output: OutputStream? = null,
        private val closeFailure: IOException? = null,
    ) : LocalSocket() {
        val sent = ByteArrayOutputStream()
        var timeout: Int? = null
        var closed = false
        override fun connect(address: LocalSocketAddress) = Unit
        override fun getPeerCredentials() = Credentials(1, uid, uid)
        override fun setSoTimeout(timeout: Int) { this.timeout = timeout }
        override fun getInputStream() = input
        override fun getOutputStream() = output ?: sent
        override fun close() {
            closed = true
            closeFailure?.let { throw it }
        }
    }

    private object Broken : OutputStream() {
        override fun write(byte: Int) = throw IOException("Broken pipe")
    }

    private object Stalled : InputStream() {
        override fun read() = throw IOException("Try again")
    }

    private fun request(token: String = this.token, next: String = this.next): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).apply { writeUTF(token); writeUTF(next) } }.toByteArray()

    private fun serve(vararg peers: Peer, publish: (String) -> Unit = { published += it }): List<Peer> = Deadline().use { deadline ->
        val waiting = ArrayDeque(peers.toList())
        val exits = mutableListOf<Int>()
        ServerHandoff(args, deadline, exit = { exits += it })
            .serve({ waiting.removeFirstOrNull() ?: throw IOException("Listener closed") }, publish)
        assertEquals(listOf(1), exits)
        assertTrue(peers.all { it.closed != (it in waiting) })
        waiting
    }

    private fun assertServesTheNextLaunchAfter(failed: Peer) {
        val following = Peer(request(next = "e".repeat(32)))
        assertEquals(emptyList<Peer>(), serve(failed, following))
        assertEquals("e".repeat(32), published.last())
        assertArrayEquals(byteArrayOf(1), following.sent.toByteArray())
    }

    private fun answer(
        token: String,
        next: String,
        reply: ByteArrayOutputStream = ByteArrayOutputStream(),
        publish: (String) -> Unit = { published += it },
    ): Boolean = Deadline().use { deadline ->
        ServerHandoff(args, deadline).answer(ByteArrayInputStream(request(token, next)), reply, publish)
        assertEquals(1, reply.size())
        DataInputStream(ByteArrayInputStream(reply.toByteArray())).readBoolean()
    }

    @Test fun validRequestIsPublishedBeforeItIsAccepted() {
        val reply = ByteArrayOutputStream()
        assertTrue(answer(token, next, reply) { published += it; assertEquals(0, reply.size()) })
        assertEquals(listOf(next), published)
    }

    @Test fun invalidTokenIsRefusedWithoutPublishing() {
        assertFalse(answer("d".repeat(32), next))
        assertEquals(emptyList<String>(), published)
    }

    @Test fun invalidNextGenerationIsRefusedWithoutPublishing() {
        for (invalid in listOf("", "short", "C".repeat(32))) assertFalse(answer(token, invalid))
        assertEquals(emptyList<String>(), published)
    }

    @Test fun failedPublicationIsNeverAnswered() {
        val reply = ByteArrayOutputStream()
        assertThrows(IllegalStateException::class.java) { answer(token, next, reply) { error("Manager rejected handshake") } }
        assertEquals(0, reply.size())
    }

    @Test fun incompleteRequestKeepsServingWithoutPublishing() {
        for (failed in listOf(Peer(ByteArray(0)), Peer(request().dropLast(1).toByteArray()), Peer(ByteArray(0), input = Stalled))) {
            published.clear()
            assertServesTheNextLaunchAfter(failed)
            assertEquals(1, published.size)
            assertEquals(0, failed.sent.size())
        }
    }

    @Test fun peerClosedBeforeTheAnswerKeepsServing() {
        assertServesTheNextLaunchAfter(Peer(request(), output = Broken))
        assertEquals(next, published.first())
    }

    @Test fun failedCloseKeepsServing() {
        val peer = Peer(request(), closeFailure = IOException("Close failed"))
        assertServesTheNextLaunchAfter(peer)
        assertArrayEquals(byteArrayOf(1), peer.sent.toByteArray())
    }

    @Test fun failedPublicationExitsWithoutAnsweringOrServingAnotherLaunch() {
        for (failure in listOf(IllegalStateException("Manager rejected handshake"), IOException("Provider died"))) {
            val peer = Peer(request(), closeFailure = IOException("Close failed"))
            val following = Peer(request())
            assertEquals(listOf(following), serve(peer, following) { throw failure })
            assertEquals(0, peer.sent.size())
        }
    }

    @Test fun failedAcceptExits() {
        assertEquals(emptyList<Peer>(), serve())
    }

    @Test fun peerWithoutTheShellUidIsNeitherReadNorAnswered() {
        val stranger = Peer(ByteArray(0), uid = SHELL_UID + 1, input = object : InputStream() {
            override fun read() = throw AssertionError("Stranger was read")
        })
        assertServesTheNextLaunchAfter(stranger)
        assertEquals(1, published.size)
        assertEquals(0, stranger.sent.size())
    }

    @Test fun theAnswerIsAwaitedLongerThanTheRequest() = Deadline().use { deadline ->
        val launch = Peer(request())
        serve(launch)
        assertEquals(5_000, launch.timeout)
        val server = Peer(byteArrayOf(1))
        ServerHandoff(args, deadline).handOver(server)
        assertEquals(20_000, server.timeout)
        assertArrayEquals(request(next = args.generation), server.sent.toByteArray())
        assertTrue(server.closed)
    }

    @Test fun serverWithoutTheShellUidReceivesNothing() = Deadline().use { deadline ->
        val stranger = Peer(byteArrayOf(1), uid = SHELL_UID + 1)
        assertThrows(IllegalStateException::class.java) { ServerHandoff(args, deadline).handOver(stranger) }
        assertEquals(0, stranger.sent.size())
    }
}
