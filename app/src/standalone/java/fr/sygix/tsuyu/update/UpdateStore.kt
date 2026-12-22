/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

private val Context.updateData by preferencesDataStore("updates", corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler { androidx.datastore.preferences.core.emptyPreferences() })

@Serializable
data class Pending(val code: Long, val version: String, val path: String, val verifiedAt: Long, val boot: Int)
@Serializable
data class StagedUpdate(val id: Int, val code: Long, val committing: Boolean = false)

@Serializable
data class UpdateSaved(
    val auto: Boolean = false,
    val prereleases: Boolean = false,
    val checkedAt: Long? = null,
    val result: String? = null,
    val retryAt: Long = 0,
    @Serializable(with = ReleasesText::class) val releases: List<Release> = emptyList(),
    val pending: Pending? = null,
    val target: Long? = null,
    val targetVersion: String? = null,
    val noticeShown: Boolean = true,
    val observed: Long? = null,
    val session: StagedUpdate? = null,
)

interface UpdateStorage {
    suspend fun read(): UpdateSaved
    suspend fun update(transform: (UpdateSaved) -> UpdateSaved): UpdateSaved
}

class UpdateStore(private val data: DataStore<Preferences>) : UpdateStorage {
    constructor(context: Context) : this(context.updateData)
    private val key = stringPreferencesKey("state")
    private val storeCleanupDone = androidx.datastore.preferences.core.booleanPreferencesKey("store_cleanup_done")

    override suspend fun read(): UpdateSaved = decode(data.data.first()[key])

    override suspend fun update(transform: (UpdateSaved) -> UpdateSaved): UpdateSaved {
        var next = UpdateSaved()
        data.edit { value ->
            next = transform(decode(value[key]))
            value[key] = encode(next)
            value.remove(storeCleanupDone)
        }
        return next
    }

    companion object {
        fun encode(saved: UpdateSaved): String = updateJson.encodeToString(saved)

        fun decode(value: String?): UpdateSaved = if (value == null) UpdateSaved() else updateJson.decodeFromString(value)
    }
}

private object ReleasesText : KSerializer<List<Release>> {
    override val descriptor = PrimitiveSerialDescriptor("fr.sygix.tsuyu.update.ReleasesText", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: List<Release>) = encoder.encodeString(Releases.encode(value))
    override fun deserialize(decoder: Decoder): List<Release> = Releases.parse(decoder.decodeString())
}
