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

internal class ServerHandoff(private val args: ServerArgs, private val deadline: Deadline) {
    private val socketName = ServerMain.socketName(args.userId, args.token)

    fun claim(): LocalServerSocket? = try { LocalServerSocket(socketName) } catch (occupied: IOException) {
        handOver()
        null
    }

    private fun handOver() {
        LocalSocket().use { peer ->
            LocalSocketConnection.connect(peer, socketName, deadline)
            peer.soTimeout = PEER_TIMEOUT_MS
            check(peer.peerCredentials.uid == SHELL_UID)
            DataOutputStream(peer.outputStream).apply { writeUTF(args.token); writeUTF(args.generation); flush() }
            check(DataInputStream(peer.inputStream).readBoolean()) { "Existing server handoff failed" }
        }
        println("TSUYU_READY_${args.generation}")
    }

    fun accept(socket: LocalServerSocket, publish: (String) -> Unit) {
        Thread {
            try {
                while (true) socket.accept().use { peer ->
                    peer.soTimeout = PEER_TIMEOUT_MS
                    if (peer.peerCredentials.uid == SHELL_UID) answer(peer.inputStream, peer.outputStream, publish)
                }
            } catch (failure: Throwable) {
                Log.e("TsuyuServer", "Handoff failed", failure)
                exitProcess(1)
            }
        }.start()
    }

    fun answer(request: InputStream, reply: OutputStream, publish: (String) -> Unit) {
        val input = DataInputStream(request)
        val token = input.readUTF()
        val next = input.readUTF()
        val valid = token == args.token && ServerArgs.isIdentifier(next)
        if (valid) publish(next)
        DataOutputStream(reply).apply { writeBoolean(valid); flush() }
    }

    private companion object {
        const val PEER_TIMEOUT_MS = 5000
    }
}
