/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import moe.shizuku.server.IShizukuApplication

internal class ClientRecord(
    val uid: Int,
    val pid: Int,
    @Volatile var installation: InstalledClientGroup,
    val api: Int,
    val callback: IShizukuApplication,
    val packageName: String,
    val process: ClientProcess? = null,
) {
    val group get() = installation.access
}
