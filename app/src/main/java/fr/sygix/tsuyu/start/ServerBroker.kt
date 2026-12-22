/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.content.Context
import android.os.Binder
import android.os.Bundle
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.ManagerContract.Key
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class ServerBroker(context: Context) {
    private val preferences = context.getSharedPreferences("launch", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow<ITsuyuServer?>(null)
    val server = mutable.asStateFlow()
    private val client = Binder()
    private var serverPid: Int? = null
    @Synchronized fun authenticateServer(pid: Int) {
        check(pid > 0 && pid == serverPid && mutable.value?.asBinder()?.isBinderAlive == true) {
            "Live authenticated server required"
        }
    }
    @Synchronized fun prepare(): Pair<String, String> {
        val token = preferences.getString("token", null) ?: nonce()
        val generation = nonce()
        check(preferences.edit().putString("token", token).putString("generation", generation).commit())
        return token to generation
    }
    @Synchronized fun receive(uid: Int, extra: Bundle, pid: Int = Binder.getCallingPid()): Bundle {
        require(uid == SHELL_UID) { "Shell provider caller required" }
        check(mutable.value?.asBinder()?.isBinderAlive != true || pid == serverPid) { "Another live server is already authenticated" }
        require(extra.getString(Key.TOKEN) == preferences.getString("token", null) && extra.getString(Key.TOKEN) != null)
        require(extra.getString(Key.GENERATION) == preferences.getString("generation", null))
        val binder = requireNotNull(extra.getBinder(Key.SERVER))
        val service = ITsuyuServer.Stub.asInterface(binder)
        require(service.uid == SHELL_UID) { "Invalid server uid" }
        binder.linkToDeath({ synchronized(this) { if (mutable.value?.asBinder() == binder) { mutable.value = null; serverPid = null } } }, 0)
        serverPid = pid
        mutable.value = service
        return Bundle().apply { putBinder(Key.CLIENT, client) }
    }
    companion object { private fun nonce() = UUID.randomUUID().toString().replace("-", "") }
}
