/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Bundle
import fr.sygix.tsuyu.ipc.ManagerContract.AUTHORITY
import fr.sygix.tsuyu.ipc.ManagerContract.Key
import fr.sygix.tsuyu.ipc.ManagerContract.Method
import org.json.JSONArray
import org.json.JSONObject

internal class ManagerStorage(private val request: (String, Bundle) -> Bundle?) : AccessStorage {
    constructor(bridge: ProviderBridge, deadline: Deadline) : this({ method, data ->
        deadline.call(Deadline.Use.STORAGE) { bridge.call(AUTHORITY, method, data) }
    })
    override fun read(): List<AccessDecision> {
        val result = request(Method.READ_ACCESS, Bundle())
        val array = JSONArray(requireNotNull(result?.getString(Key.ACCESS)))
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val members = item.getJSONObject("members")
            AccessDecision(AccessGroup(item.getInt("uid"), members.keys().asSequence().associateWith { members.getString(it) }), item.getBoolean("allowed"))
        }
    }
    override fun write(decisions: List<AccessDecision>) {
        val array = JSONArray()
        decisions.forEach { array.put(JSONObject().put("uid", it.group.uid).put("members", JSONObject(it.group.members)).put("allowed", it.allowed)) }
        check(request(Method.WRITE_ACCESS, Bundle().apply { putString(Key.ACCESS, array.toString()) })?.getBoolean(Key.SAVED) == true)
    }
}
