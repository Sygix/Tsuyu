/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.util.Log
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.system.exitProcess

internal class ServerHandoff(
    private val args: ServerArgs,
    private val deadline: Deadline,
    private val exit: (Int) -> Unit = { status -> exitProcess(status) },
) {
    private val socketName = ServerMain.socketName(args.userId, args.token)

    fun claim(): LocalServerSocket? = try { LocalServerSocket(socketName) } catch (occupied: IOException) {
        handOver()
        null
    }

    fun handOver(server: LocalSocket = LocalSocket()) {
        server.use { peer ->
            LocalSocketConnection.connect(peer, socketName, deadline)
            peer.soTimeout = ANSWER_TIMEOUT_MS
            check(peer.peerCredentials.uid == SHELL_UID)
            DataOutputStream(peer.outputStream).apply { writeUTF(args.token); writeUTF(args.generation); flush() }
            check(DataInputStream(peer.inputStream).readBoolean()) { "Existing server handoff failed" }
        }
        println("TSUYU_READY_${args.generation}")
    }

    fun accept(socket: LocalServerSocket, publish: (String) -> Unit) {
        Thread { serve(socket::accept, publish) }.start()
    }

    fun serve(accept: () -> LocalSocket, publish: (String) -> Unit) {
        try {
            while (true) serve(accept(), publish)
        } catch (failure: Throwable) {
            Log.e("TsuyuServer", "Handoff failed", failure)
            exit(1)
        }
    }

    private fun serve(connection: LocalSocket, publish: (String) -> Unit) {
        try {
            connection.use { peer ->
                peer.soTimeout = REQUEST_TIMEOUT_MS
                if (peer.peerCredentials.uid == SHELL_UID) answer(peer.inputStream, peer.outputStream, publish)
            }
        } catch (failure: IOException) {
            Log.w("TsuyuServer", "Handoff connection failed; waiting for the next launch", failure)
        }
    }

    fun answer(request: InputStream, reply: OutputStream, publish: (String) -> Unit) {
        val input = DataInputStream(request)
        val token = input.readUTF()
        val next = input.readUTF()
        val valid = token == args.token && ServerArgs.isIdentifier(next)
        if (valid) {
            try { publish(next) }
            catch (failure: IOException) { throw IllegalStateException("Handoff publication failed", failure) }
        }
        DataOutputStream(reply).apply { writeBoolean(valid); flush() }
    }

    private companion object {
        const val ANSWER_TIMEOUT_MS = 20_000
        const val REQUEST_TIMEOUT_MS = 5_000
    }
}
