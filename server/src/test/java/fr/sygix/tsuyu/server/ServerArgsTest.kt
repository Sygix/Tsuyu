/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import org.junit.Assert.*
import org.junit.Test

class ServerArgsTest {
    private val token = "0123456789abcdef".repeat(2)
    private val generation = "f".repeat(32)

    @Test fun validArgumentsAreReadInLaunchOrder() {
        for (user in listOf(0, 10, 21474)) {
            val args = ServerArgs.parse(arrayOf("/data/app/base.apk", token, generation, "$user"))
            assertEquals("/data/app/base.apk", args.apkPath)
            assertEquals(token, args.token)
            assertEquals(generation, args.generation)
            assertEquals(user, args.userId)
        }
    }

    @Test fun malformedArgumentsAreRejected() {
        val identifiers = listOf("", "a".repeat(31), "a".repeat(33), "A".repeat(32), "g".repeat(32), token + "\n")
        val cases = listOf(emptyList(), listOf("apk", token, generation), listOf("apk", token, generation, "0", "extra")) +
            identifiers.map { listOf("apk", it, generation, "0") } +
            identifiers.map { listOf("apk", token, it, "0") } +
            listOf("-1", "21475", "", "user", "99999999999").map { listOf("apk", token, generation, it) }
        cases.forEach { args ->
            assertThrows("$args", IllegalArgumentException::class.java) { ServerArgs.parse(args.toTypedArray()) }
        }
    }
}
