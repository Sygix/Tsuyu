/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

internal class ServerArgs private constructor(
    val apkPath: String,
    val token: String,
    val generation: String,
    val userId: Int,
) {
    companion object {
        private val IDENTIFIER = Regex("[a-f0-9]{32}")

        fun isIdentifier(value: String) = value.matches(IDENTIFIER)

        fun parse(args: Array<String>): ServerArgs {
            require(args.size == 4 && isIdentifier(args[1]) && isIdentifier(args[2]))
            return ServerArgs(args[0], args[1], args[2], args[3].toInt().also { require(it in 0..21474) })
        }
    }
}
