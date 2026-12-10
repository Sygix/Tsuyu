/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

data class AccessGroup(val uid: Int, val members: Map<String, String>) {
    init { require(uid >= 0 && members.isNotEmpty() && members.all { it.key.isNotBlank() && it.value.isNotBlank() }) }
}
data class AccessDecision(val group: AccessGroup, val allowed: Boolean)
interface AccessStorage {
    fun read(): List<AccessDecision>
    fun write(decisions: List<AccessDecision>)
}
class AccessAuthority(
    private val resolve: (Int) -> AccessGroup,
    private val storage: AccessStorage,
    private val changed: () -> Unit = {},
) {
    private var saved: List<AccessDecision>? = null
    @Synchronized fun invalidate() { saved = null }
    @Synchronized fun reload() { saved = null; saved = storage.read() }
    private fun read(): List<AccessDecision> = saved ?: storage.read().also { saved = it }
    private fun write(decisions: List<AccessDecision>) {
        saved = null
        storage.write(decisions)
        saved = decisions
        changed()
    }
    @Synchronized internal fun decision(uid: Int): AccessDecision? {
        val group = resolve(uid)
        val decisions = read()
        if (hasStaleDecision(group, decisions)) {
            write(decisions.filterNot { it.group.uid == uid })
            return null
        }
        return decisions.singleOrNull { it.group == group }
    }
    @Synchronized internal fun decidedUids(): List<Int> = read().map { it.group.uid }
    @Synchronized internal fun inspectDecision(group: AccessGroup): AccessDecision? {
        val decisions = read()
        return if (hasStaleDecision(group, decisions)) null else decisions.singleOrNull { it.group == group }
    }
    private fun hasStaleDecision(group: AccessGroup, decisions: List<AccessDecision>): Boolean =
        decisions.any { it.group.uid == group.uid && it.group != group }

    fun allowed(uid: Int): Boolean = decision(uid)?.allowed == true
    fun rationale(uid: Int): Boolean = decision(uid)?.allowed == false
    @Synchronized fun decide(uid: Int, allowed: Boolean) {
        val group = resolve(uid)
        write(read().filterNot { it.group.uid == uid } + AccessDecision(group, allowed))
    }
    @Synchronized fun decide(expected: AccessGroup, allowed: Boolean) {
        check(resolve(expected.uid) == expected) { "Consent identity changed" }
        write(read().filterNot { it.group.uid == expected.uid } + AccessDecision(expected, allowed))
    }
    @Synchronized internal fun clear(expected: AccessDecision) {
        val decisions = read()
        if (expected in decisions) write(decisions - expected)
    }
    @Synchronized fun reset(uid: Int, expected: AccessGroup? = null): Boolean {
        val group = try { resolve(uid) } catch (missing: Exception) { return false }
        if (expected != null && group != expected) return false
        val decisions = read()
        if (decisions.none { it.group == group && !it.allowed }) return false
        write(decisions.filterNot { it.group.uid == uid })
        return true
    }
}
