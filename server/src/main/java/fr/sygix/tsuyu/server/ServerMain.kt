/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.Context
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Looper
import android.os.Process
import android.system.Os
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

object ServerMain {
    private const val PACKAGE = "fr.sygix.tsuyu"
    private var packageWatch: PackageWatch? = null
    @JvmStatic fun main(args: Array<String>) {
        try { run(args) } catch (error: Throwable) {
            val generation = args.getOrNull(2)?.takeIf { it.matches(Regex("[a-f0-9]{32}")) }
            if (generation != null) println("TSUYU_FAILED_$generation")
            Log.e("TsuyuServer", "Startup failed", error)
            exitProcess(1)
        }
    }
    internal fun socketName(userId: Int, token: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        return "$PACKAGE.server.$userId." + digest.joinToString("") { "%02x".format(it) }.take(32)
    }
    private fun run(args: Array<String>) {
        check(Os.getuid() == 2000) { "Shell uid required" }
        require(args.size == 4 && args[1].matches(Regex("[a-f0-9]{32}")) && args[2].matches(Regex("[a-f0-9]{32}")))
        HiddenApiAccess.enable()
        val userId = args[3].toInt().also { require(it in 0..21474) }
        val socketName = socketName(userId, args[1])
        val socket = try { LocalServerSocket(socketName) } catch (occupied: java.io.IOException) {
            LocalSocket().use { peer ->
                LocalSocketConnection.connect(peer, socketName)
                peer.soTimeout = 5000
                check(peer.peerCredentials.uid == 2000)
                DataOutputStream(peer.outputStream).apply { writeUTF(args[1]); writeUTF(args[2]); flush() }
                check(DataInputStream(peer.inputStream).readBoolean()) { "Existing server handoff failed" }
            }
            println("TSUYU_READY_${args[2]}")
            return
        }
        Looper.prepareMainLooper()
        val thread = Class.forName("android.app.ActivityThread")
        val activityThread = thread.getDeclaredMethod("systemMain").invoke(null)
        val context = thread.getDeclaredMethod("getSystemContext").invoke(activityThread) as Context
        val executor = ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS, ArrayBlockingQueue(16)).apply {
            allowCoreThreadTimeOut(true)
        }
        val info = executor.submit<android.content.pm.ApplicationInfo> { requireNotNull(rikka.hidden.compat.PackageManagerApis.getApplicationInfo(PACKAGE, 0, userId)) }.get(5, TimeUnit.SECONDS)
        check(info.sourceDir == args[0]) { "Installed APK changed" }
        val managerUid = info.uid
        val bridge = ProviderBridge(managerUid / 100000)
        val events = Executors.newSingleThreadScheduledExecutor()
        val ready = AtomicBoolean(false)
        val deadline = Deadline()
        val storage = ManagerStorage(bridge, deadline)
        val identities = ClientIdentity(deadline)
        val catalog = ClientCatalog(userId)
        val diagnosticsChanges = DiagnosticsChanges()
        val diagnosticDelivery = DiagnosticDeliveryEvidence(diagnosticsChanges::changed)
        fun event(method: String, data: android.os.Bundle) {
            try { deadline.call { bridge.call("fr.sygix.tsuyu.manager", method, data) } }
            catch (failure: Exception) { Log.e("TsuyuServer", "Manager status delivery failed", failure) }
        }
        val failure = { event("compatibilityFailure", android.os.Bundle()) }
        val access = AccessAuthority(identities::resolve, storage, diagnosticsChanges::changed)
        val accessEventPending = AtomicBoolean()
        val sessions = ProcessSession(args[0])
        val clients = ClientService(
            managerUid, access, identities, deadline, { exitProcess(0) },
            UserServices(args[0], managerUid / 100000),
            onRequestEnded = { token, outcome ->
                event("requestEnded", android.os.Bundle().apply {
                    putString("request", token)
                    putInt("outcome", outcome.wire)
                })
            },
            onAccessChanged = {
                if (accessEventPending.compareAndSet(false, true)) events.execute {
                    accessEventPending.set(false)
                    event("accessChanged", android.os.Bundle())
                }
            },
            reportFailure = failure,
            launchProcess = { command, environment, directory -> sessions.launch(command, environment, directory) },
            diagnosticsChanged = diagnosticsChanges::changed,
        )
        val observePackages = identities.packageObservation(userId, {
            access.invalidate()
            events.execute(clients::identitiesChanged)
        }, packageChanged = { intent ->
            if (intent.action == android.content.Intent.ACTION_PACKAGE_REMOVED) {
                intent.data?.schemeSpecificPart?.let(diagnosticDelivery::forget)
            }
            diagnosticsChanges.changed()
        })
        observePackages()
        val updates = updateInstallation(context, userId, managerUid)
        Runtime.getRuntime().addShutdownHook(Thread {
            ready.set(false)
            Cleanup.run(listOf(clients::shutdown, updates::shutdown))
        })
        val binder = ServerControl(
            managerUid, ready::get, { exitProcess(0) }, clients = clients,
            persistence = PersistenceControl(AndroidPersistenceCommands(), userId, managerUid, android.os.Build.VERSION.SDK_INT),
            updates = updates,
            diagnostics = ClientDiagnostics(deadline, catalog::installed, catalog::current, identities::inspect,
                clients::diagnosticConsent, clients::diagnosticAttachments, diagnosticDelivery, observePackages),
            diagnosticsChanges = diagnosticsChanges,
        )
        val delivery = ClientDelivery(
            clients, managerUid / 100000, deadline, failure,
            reportSuccess = { event("compatibilitySuccess", android.os.Bundle()) },
            reportClient = clients::deliveryResult,
            reportProcessDeath = clients::processDied,
            catalog = catalog,
            diagnosticDelivery = diagnosticDelivery,
        )
        fun snapshot(): PackageStamp? = try {
            rikka.hidden.compat.PackageManagerApis.getPackageInfo(PACKAGE, 0, userId)?.let { installed ->
                PackageStamp(requireNotNull(installed.applicationInfo).sourceDir, installed.lastUpdateTime, requireNotNull(installed.applicationInfo).uid)
            }
        } catch (missing: android.content.pm.PackageManager.NameNotFoundException) { null }
        val installed = executor.submit<PackageStamp?> { snapshot() }.get(5, TimeUnit.SECONDS)
        val watch = PackageWatch(requireNotNull(installed), ::snapshot, { exitProcess(0) }, args[0], managerUid)
        packageWatch = watch
        check(executor.submit<Boolean> { watch.reconcile() }.get(5, TimeUnit.SECONDS))
        var generation = args[2]
        lateinit var reconnect: (Int) -> Unit
        val publishing = Any()
        var manager: android.os.IBinder? = null
        val managerDied = android.os.IBinder.DeathRecipient { ready.set(false); events.schedule({ reconnect(0) }, 250, TimeUnit.MILLISECONDS) }
        fun publish(nextGeneration: String) = synchronized(publishing) {
            val observationFailed = delivery.processObservationFailed
            val call = executor.submit<android.os.IBinder> { bridge.publish(binder, args[1], nextGeneration, observationFailed) }
            val client = try { call.get(5, TimeUnit.SECONDS) } finally { if (!call.isDone) call.cancel(true) }
            val checkPackage = executor.submit<Boolean> { watch.reconcile() }
            checkPackage.get(5, TimeUnit.SECONDS)
            generation = nextGeneration
            identities.invalidate()
            access.reload()
            manager?.let { previous -> try { previous.unlinkToDeath(managerDied, 0) } catch (missing: NoSuchElementException) { Log.w("TsuyuServer", "Manager death link already gone", missing) } }
            client.linkToDeath(managerDied, 0)
            manager = client
            ready.set(true)
            if (!observationFailed && delivery.processObservationFailed) failure()
            diagnosticsChanges.changed()
        }
        reconnect = { attempt ->
            try {
                val reconcile = executor.submit<Boolean> { watch.reconcile() }
                try { reconcile.get(5, TimeUnit.SECONDS) } finally { if (!reconcile.isDone) reconcile.cancel(true) }
                publish(generation)
            } catch (failure: Throwable) {
                Log.e("TsuyuServer", "Manager lifecycle reconciliation failed", failure)
                if (attempt < 2) events.schedule({ reconnect(attempt + 1) }, 500, TimeUnit.MILLISECONDS)
                else exitProcess(1)
            }
        }
        publish(generation)
        delivery.start()
        Thread {
            try {
                while (true) socket.accept().use { peer ->
                    peer.soTimeout = 5000
                    if (peer.peerCredentials.uid == 2000) {
                        val input = DataInputStream(peer.inputStream)
                        val token = input.readUTF()
                        val next = input.readUTF()
                        val valid = token == args[1] && next.matches(Regex("[a-f0-9]{32}"))
                        if (valid) publish(next)
                        DataOutputStream(peer.outputStream).apply { writeBoolean(valid); flush() }
                    }
                }
            } catch (failure: Throwable) {
                Log.e("TsuyuServer", "Handoff failed", failure)
                exitProcess(1)
            }
        }.start()
        Log.i("TsuyuServer", "Server ready uid=${Process.myUid()}")
        println("TSUYU_READY_${args[2]}")
        Looper.loop()
        socket.close()
        executor.shutdownNow()
        events.shutdownNow()
    }
}
