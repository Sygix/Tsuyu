/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.*
import org.junit.Test

class ServerHandoffTest {
    private val token = "a".repeat(32)
    private val next = "c".repeat(32)
    private val published = mutableListOf<String>()

    private fun answer(
        token: String,
        next: String,
        reply: ByteArrayOutputStream = ByteArrayOutputStream(),
        publish: (String) -> Unit = { published += it },
    ): Boolean = Deadline().use { deadline ->
        val request = ByteArrayOutputStream()
        DataOutputStream(request).apply { writeUTF(token); writeUTF(next) }
        ServerHandoff(ServerArgs.parse(arrayOf("apk", this.token, "b".repeat(32), "0")), deadline)
            .answer(ByteArrayInputStream(request.toByteArray()), reply, publish)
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
}
