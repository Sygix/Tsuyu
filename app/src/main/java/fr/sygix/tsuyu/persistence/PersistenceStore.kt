/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import fr.sygix.tsuyu.LossMarker
import fr.sygix.tsuyu.lostKey
import fr.sygix.tsuyu.lostOnCorruption
import fr.sygix.tsuyu.transact
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.persistenceData by preferencesDataStore("persistence", corruptionHandler = lostOnCorruption)

data class StoredPersistence(
    val enabled: Boolean = false,
    val record: RestartRecord = RestartRecord(),
    val keyRefresh: KeyRefreshOutcome = KeyRefreshOutcome.NONE,
    val paused: Boolean = false,
    val generation: Long = 0,
    val lostBefore: Boolean = false,
) {
    val authorizedBefore
        get() = enabled || keyRefresh == KeyRefreshOutcome.CURRENT ||
            record.outcome == RestartOutcome.RUNNING || record.outcome == RestartOutcome.RECOVERED
}

interface PersistenceStorage {
    suspend fun read(): StoredPersistence
    suspend fun readEvent(id: String): StoredPersistence
    suspend fun enable()
    suspend fun reserve(id: String, now: Long): RestartRecord?
    suspend fun complete(record: RestartRecord, result: RestartOutcome)
    suspend fun recovered()
    suspend fun disable()
    suspend fun pause()
    suspend fun resume(ready: () -> Boolean): Boolean
    suspend fun keyRefreshed(outcome: KeyRefreshOutcome)
}

class PersistenceStore(private val data: DataStore<Preferences>) : PersistenceStorage {
    constructor(context: Context) : this(context.persistenceData)
    internal val loss = LossMarker(data)
    private val enabled = booleanPreferencesKey("enabled")
    private val current = stringPreferencesKey("event")
    private val ledger = stringPreferencesKey("ledger")
    private val keyRefresh = stringPreferencesKey("key_refresh")
    private val paused = booleanPreferencesKey("manual_pause")
    private val generation = longPreferencesKey("activation_generation")

    private fun records(value: Preferences): Map<String, RestartRecord> {
        val json = JSONObject(value[ledger] ?: "{}")
        return json.keys().asSequence().associateWith { id ->
            val item = json.getJSONObject(id)
            RestartRecord(id, item.getLong("started"), item.getInt("attempts"), RestartOutcome.decode(item.getString("outcome")))
        }
    }

    private fun currentEvent(value: Preferences): String = value[current] ?: ""

    private fun encode(records: Map<String, RestartRecord>): String = JSONObject().apply {
        records.forEach { (id, record) ->
            put(id, JSONObject().put("started", record.started).put("attempts", record.attempts).put("outcome", record.outcome.name))
        }
    }.toString()

    private fun save(value: MutablePreferences, records: Map<String, RestartRecord>, selected: String) {
        value[ledger] = encode(records)
        value[current] = selected
    }

    private fun decode(value: Preferences, event: String = currentEvent(value)) = StoredPersistence(
        value[enabled] ?: false,
        records(value)[event] ?: RestartRecord(),
        KeyRefreshOutcome.entries.firstOrNull { it.name == value[keyRefresh] } ?: KeyRefreshOutcome.NONE,
        value[paused] ?: false,
        value[generation] ?: 0,
        lostKey in value,
    )

    val state = data.data.map { decode(it) }
    override suspend fun read() = state.first()
    override suspend fun readEvent(id: String): StoredPersistence {
        val value = data.data.first()
        return decode(value, id)
    }
    override suspend fun enable() {
        data.edit { value ->
            save(value, records(value), currentEvent(value))
            value[enabled] = true
        }
    }
    override suspend fun recovered() {
        data.edit { value ->
            save(value, records(value) + (MANUAL to RestartRecord(MANUAL, outcome = RestartOutcome.RECOVERED)), MANUAL)
        }
    }
    override suspend fun disable() {
        data.edit { value ->
            value[enabled] = false
            value.remove(keyRefresh)
        }
    }
    override suspend fun pause() {
        data.edit { value ->
            if (value[paused] != true) {
                value[paused] = true
                value[generation] = (value[generation] ?: 0) + 1
            }
        }
    }
    override suspend fun resume(ready: () -> Boolean): Boolean = data.transact { value ->
        val verified = ready()
        if (verified) value.remove(paused)
        verified
    }
    override suspend fun keyRefreshed(outcome: KeyRefreshOutcome) {
        data.edit { it[keyRefresh] = outcome.name }
    }
    override suspend fun reserve(id: String, now: Long): RestartRecord? = data.transact { value ->
        if (value[enabled] != true || value[paused] == true) return@transact null
        val all = records(value).filterKeys { key -> epoch(key) == epoch(id) }
        RestartBudget.reserve(all, id, now)?.also { record -> save(value, all + (id to record), id) }
    }
    override suspend fun complete(record: RestartRecord, result: RestartOutcome) {
        data.edit { value ->
            val all = records(value)
            if (value[paused] != true && all[record.event]?.attempts == record.attempts) {
                save(value, all + (record.event to record.copy(outcome = result)), currentEvent(value))
            }
        }
    }

    companion object {
        internal const val MANUAL = "manual"
        internal fun epoch(event: String): String = event.substringAfter(':').substringBefore(':')
    }
}
