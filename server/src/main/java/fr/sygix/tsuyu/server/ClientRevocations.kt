/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.util.Log
import java.util.concurrent.ConcurrentHashMap

internal class ClientRevocations(
    private val access: AccessAuthority,
    private val resolve: (Int) -> AccessGroup,
    private val cancelRequests: (Int) -> Unit,
    private val stopProcesses: (Int) -> Unit,
    private val stopServices: (Int) -> Unit,
    private val stopClient: (String, Int) -> Unit,
    private val changed: () -> Unit = {},
) {
    private data class Pending(val group: AccessGroup, val explicit: Boolean, val durable: AccessDecision?)

    private val pending = ConcurrentHashMap<Int, Pending>()
    val uids: Set<Int> get() = pending.keys
    fun group(uid: Int): AccessGroup? = pending[uid]?.group
    fun contains(uid: Int): Boolean = pending.containsKey(uid)

    fun expire(group: AccessGroup) = clean(Pending(group, explicit = false, durable = null))

    fun revoke(uid: Int, group: AccessGroup?, durable: AccessDecision?): Boolean {
        val cleanup = pending[uid] ?: group?.let { Pending(it, explicit = true, durable) } ?: return false
        clean(cleanup)
        return true
    }

    private fun clean(cleanup: Pending) {
        val group = cleanup.group
        val uid = group.uid
        pending[uid] = cleanup
        changed()
        val owned = listOf({ stopProcesses(uid) }, { stopServices(uid) })
        val explicit = if (cleanup.explicit) listOf(
            { cleanup.durable?.let(access::clear); Unit },
            {
                val current = try { resolve(uid) } catch (failure: Exception) {
                    Log.w("TsuyuServer", "Client identity unavailable during cleanup", failure)
                    null
                }
                if (current == group) {
                    Cleanup.run(group.members.keys.map { name -> { stopClient(name, uid / PER_USER_RANGE) } })
                }
            },
        ) else emptyList()
        Cleanup.run(listOf({ cancelRequests(uid) }) + owned + explicit)
        pending.remove(uid, cleanup)
        changed()
    }

    companion object {
        private const val PER_USER_RANGE = 100_000
    }
}
