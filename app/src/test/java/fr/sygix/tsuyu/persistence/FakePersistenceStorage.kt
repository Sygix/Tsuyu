/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

open class FakePersistenceStorage(enabled: Boolean = false) : PersistenceStorage {
    private var enabled = enabled
    private var selected = ""
    private var records = emptyMap<String, RestartRecord>()
    private var keyRefresh = KeyRefreshOutcome.NONE
    private var paused = false
    private var generation = 0L
    var value: StoredPersistence
        get() = StoredPersistence(enabled, records[selected] ?: RestartRecord(), keyRefresh, paused, generation)
        set(value) {
            enabled = value.enabled
            keyRefresh = value.keyRefresh
            paused = value.paused
            generation = value.generation
            selected = value.record.event
            records = if (selected.isEmpty()) emptyMap() else mapOf(selected to value.record)
        }
    override suspend fun read() = value
    override suspend fun readEvent(id: String) = read().copy(record = records[id] ?: RestartRecord())
    override suspend fun enable() { enabled = true }
    override suspend fun reserve(id: String, now: Long): RestartRecord? {
        if (!enabled || paused) return null
        val currentEpoch = records.filterKeys { PersistenceStore.epoch(it) == PersistenceStore.epoch(id) }
        return RestartBudget.reserve(currentEpoch, id, now)?.also { record ->
            records = currentEpoch + (id to record)
            selected = id
        }
    }
    override suspend fun complete(record: RestartRecord, result: RestartOutcome) {
        if (records[record.event]?.attempts == record.attempts) {
            records += record.event to record.copy(outcome = result)
        }
    }
    override suspend fun disable() { enabled = false; keyRefresh = KeyRefreshOutcome.NONE }
    override suspend fun pause() { if (!paused) { paused = true; generation++ } }
    override suspend fun resume(ready: () -> Boolean): Boolean {
        if (!ready()) return false
        paused = false
        return true
    }
    override suspend fun recovered() {
        selected = PersistenceStore.MANUAL
        records += selected to RestartRecord(selected, outcome = RestartOutcome.RECOVERED)
    }
    override suspend fun keyRefreshed(outcome: KeyRefreshOutcome) { keyRefresh = outcome }
}
