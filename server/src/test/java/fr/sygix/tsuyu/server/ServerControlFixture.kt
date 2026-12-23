/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Binder
import android.os.Process
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal const val MANAGER_UID = 10100
internal const val CLIENT_UID = 10001

internal fun serverControl(
    managerUid: Int = MANAGER_UID,
    ready: () -> Boolean = { true },
    stop: () -> Unit = {},
    caller: () -> Int = Binder::getCallingUid,
    processUid: () -> Int = { Process.SHELL_UID },
    clients: ClientService = clientService(managerUid, caller),
    persistence: PersistenceControl = PersistenceControl({ error("Unexpected persistence command") }),
    updates: UpdateInstallation = UpdateInstallation { _, _, _, _, _ -> error("Unexpected update") },
    diagnostics: ClientDiagnostics = clientDiagnostics { error("Unexpected diagnostics") },
    diagnosticsChanges: DiagnosticsChanges = DiagnosticsChanges(),
) = ServerControl(
    managerUid = managerUid,
    ready = ready,
    stop = stop,
    caller = caller,
    processUid = processUid,
    clients = clients,
    persistence = persistence,
    updates = updates,
    diagnostics = diagnostics,
    diagnosticsChanges = diagnosticsChanges,
)

internal fun clientService(
    managerUid: Int = MANAGER_UID,
    caller: () -> Int = Binder::getCallingUid,
    storage: AccessStorage = MemoryStorage(),
    showRequest: (String, Int) -> Unit = { _, _ -> },
    launchProcess: (Array<out String>) -> java.lang.Process = { error("Unexpected command: ${it.toList()}") },
): ClientService {
    val deadline = Deadline()
    val identities = ClientIdentity(deadline) { uid -> AccessGroup(uid, mapOf("client" to "signer")) }
    return ClientService(
        managerUid, AccessAuthority(identities::resolve, storage), identities, deadline, {},
        UserServices("unused", 0), caller, { 123 }, { "shell-context" },
        elapsed = { 0 }, showRequest = showRequest, stopClient = { _, _ -> }, observeProcess = { _, _ -> LiveProcess },
        launchProcess = { command, _, _ -> launchProcess(command) },
    )
}

internal fun clientDiagnostics(observePackages: () -> Boolean) = ClientDiagnostics(
    Deadline(), { emptyList() }, { null }, { error("Unexpected client") }, { error("Unexpected consent") },
    { emptyList() }, DiagnosticDeliveryEvidence {}, observePackages,
)

internal fun AccessAuthority.allowed(uid: Int): Boolean = decision(uid)?.allowed == true

internal class MemoryStorage(var decisions: List<AccessDecision> = emptyList()) : AccessStorage {
    override fun read() = decisions
    override fun write(decisions: List<AccessDecision>) { this.decisions = decisions }
}

internal class Supervisor(private val output: String = "") : java.lang.Process() {
    val stopped = CountDownLatch(1)
    override fun getInputStream() = output.byteInputStream()
    override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
    override fun getOutputStream() = ByteArrayOutputStream()
    override fun waitFor(): Int { stopped.await(); return 137 }
    override fun waitFor(timeout: Long, unit: TimeUnit) = stopped.await(timeout, unit)
    override fun exitValue() = if (isAlive) throw IllegalThreadStateException() else 137
    override fun isAlive() = stopped.count != 0L
    override fun destroy() = stopped.countDown()
}

private object LiveProcess : ClientProcess {
    override fun liveness() = ProcessLiveness.ALIVE
    override fun close() = Unit
}
