/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

internal class ServerGraph(args: ServerArgs, managerUid: Int, context: Context, private val deadline: Deadline) {
    val bridge = ProviderBridge(managerUid / 100000)
    val events = Executors.newSingleThreadScheduledExecutor()
    val ready = AtomicBoolean(false)
    val identities = ClientIdentity(deadline)
    private val catalog = ClientCatalog(args.userId)
    val diagnosticsChanges = DiagnosticsChanges()
    private val diagnosticDelivery = DiagnosticDeliveryEvidence(diagnosticsChanges::changed)
    val access = AccessAuthority(identities::resolve, ManagerStorage(bridge, deadline), diagnosticsChanges::changed)
    private val accessEventPending = AtomicBoolean()
    private val sessions = ProcessSession(args.apkPath)
    private val clients = ClientService(
        managerUid, access, identities, deadline, { exitProcess(0) },
        UserServices(args.apkPath, managerUid / 100000),
        onRequestEnded = { token, outcome ->
            event("requestEnded", Bundle().apply {
                putString("request", token)
                putInt("outcome", outcome.wire)
            })
        },
        onAccessChanged = {
            if (accessEventPending.compareAndSet(false, true)) events.execute {
                accessEventPending.set(false)
                event("accessChanged", Bundle())
            }
        },
        reportFailure = ::reportFailure,
        launchProcess = { command, environment, directory -> sessions.launch(command, environment, directory) },
        diagnosticsChanged = diagnosticsChanges::changed,
    )
    private val observePackages = identities.packageObservation(args.userId, {
        access.invalidate()
        events.execute(clients::identitiesChanged)
    }, packageChanged = { intent ->
        if (intent.action == Intent.ACTION_PACKAGE_REMOVED) {
            intent.data?.schemeSpecificPart?.let(diagnosticDelivery::forget)
        }
        diagnosticsChanges.changed()
    })
    private val updates: UpdateInstallation

    init {
        observePackages()
        updates = updateInstallation(context, args.userId, managerUid)
        Runtime.getRuntime().addShutdownHook(Thread {
            ready.set(false)
            Cleanup.run(listOf(clients::shutdown, updates::shutdown))
        })
    }

    val binder = ServerControl(
        managerUid, ready::get, { exitProcess(0) }, clients = clients,
        persistence = PersistenceControl(AndroidPersistenceCommands(), args.userId, managerUid, Build.VERSION.SDK_INT),
        updates = updates,
        diagnostics = ClientDiagnostics(deadline, catalog::installed, catalog::current, identities::inspect,
            clients::diagnosticConsent, clients::diagnosticAttachments, diagnosticDelivery, observePackages),
        diagnosticsChanges = diagnosticsChanges,
    )
    val delivery = ClientDelivery(
        clients, managerUid / 100000, deadline, ::reportFailure,
        reportSuccess = { event("compatibilitySuccess", Bundle()) },
        reportClient = clients::deliveryResult,
        reportProcessDeath = clients::processDied,
        catalog = catalog,
        diagnosticDelivery = diagnosticDelivery,
    )

    fun reportFailure() { event("compatibilityFailure", Bundle()) }

    private fun event(method: String, data: Bundle) {
        try { deadline.call { bridge.call("fr.sygix.tsuyu.manager", method, data) } }
        catch (failure: Exception) { Log.e("TsuyuServer", "Manager status delivery failed", failure) }
    }
}
