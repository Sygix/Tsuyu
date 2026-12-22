/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ipc.ConsentEnd
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.ManagerContract.Key
import fr.sygix.tsuyu.ipc.ManagerContract.Method
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import kotlinx.coroutines.flow.update

class ManagerProvider : ContentProvider() {
    override fun onCreate(): Boolean = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val uid = Binder.getCallingUid()
        val pid = Binder.getCallingPid()
        require(uid == SHELL_UID && extras != null)
        val identity = Binder.clearCallingIdentity()
        try {
            val graph = TsuyuGraph.get(requireNotNull(context))
            if (method != Method.SEND_SERVER && method != Method.ATTACH_USER_SERVICE) graph.broker.authenticateServer(pid)
            return when (method) {
                Method.SEND_SERVER -> graph.broker.receive(uid, extras, pid).also {
                    graph.compatibility.value = !extras.getBoolean(Key.PROCESS_OBSERVATION_FAILED)
                }
                Method.READ_ACCESS -> Bundle().apply { putString(Key.ACCESS, graph.consent.read()) }
                Method.WRITE_ACCESS -> Bundle().apply { graph.consent.write(requireNotNull(extras.getString(Key.ACCESS))); putBoolean(Key.SAVED, true) }
                Method.ATTACH_USER_SERVICE -> {
                    val server = requireNotNull(graph.broker.server.value).clientService
                    extras.putInt("childPid", pid)
                    moe.shizuku.server.IShizukuService.Stub.asInterface(server).attachUserService(requireNotNull(extras.getBinder("service")), extras)
                    Bundle().apply { putBinder("server", server) }
                }
                Method.REQUEST_ENDED -> Bundle().apply {
                    val token = requireNotNull(extras.getString(Key.REQUEST))
                    val outcome = ConsentOutcome.fromWire(extras.getInt(Key.OUTCOME, ConsentOutcome.EXPIRED.wire))
                    check(graph.requestEnded.tryEmit(ConsentEnd(token, outcome)))
                }
                Method.ACCESS_CHANGED -> Bundle().apply { graph.accessRevision.update { it + 1 } }
                Method.COMPATIBILITY_FAILURE -> Bundle().apply { graph.compatibility.value = false }
                Method.COMPATIBILITY_SUCCESS -> Bundle().apply { graph.compatibility.value = true }
                else -> throw IllegalArgumentException("Unknown manager operation")
            }
        }
        finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
