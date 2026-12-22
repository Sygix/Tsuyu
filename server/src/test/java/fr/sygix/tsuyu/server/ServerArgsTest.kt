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

    private fun rejects(vararg args: String) {
        assertThrows(IllegalArgumentException::class.java) { ServerArgs.parse(arrayOf(*args)) }
    }

    @Test fun validArgumentsAreReadInLaunchOrder() {
        for (user in listOf(0, 10, 21474)) {
            val args = ServerArgs.parse(arrayOf("/data/app/base.apk", token, generation, "$user"))
            assertEquals("/data/app/base.apk", args.apkPath)
            assertEquals(token, args.token)
            assertEquals(generation, args.generation)
            assertEquals(user, args.userId)
        }
    }

    @Test fun wrongArgumentCountIsRejected() {
        rejects()
        rejects("apk", token, generation)
        rejects("apk", token, generation, "0", "extra")
    }

    @Test fun malformedTokenOrGenerationIsRejected() {
        for (invalid in listOf("", "a".repeat(31), "a".repeat(33), "A".repeat(32), "g".repeat(32), token + "\n")) {
            rejects("apk", invalid, generation, "0")
            rejects("apk", token, invalid, "0")
        }
    }

    @Test fun userIdOutsideTheAndroidRangeOrNotANumberIsRejected() {
        for (invalid in listOf("-1", "21475", "", "user", "99999999999")) rejects("apk", token, generation, invalid)
    }
}
