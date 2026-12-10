/*
 * Copyright (C) RikkaW and contributors
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: Apache-2.0
 * Modified by Sygix from Shizuku/server/src/main/java/rikka/shizuku/server/BinderSender.java.
 */

package fr.sygix.tsuyu.server

import android.os.Bundle
import android.os.IBinder
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import moe.shizuku.api.BinderContainer
import rikka.hidden.compat.ActivityManagerApis
import rikka.hidden.compat.adapter.ProcessObserverAdapter
import rikka.hidden.compat.adapter.UidObserverAdapter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class ClientDelivery(
    private val binder: IBinder,
    private val userId: Int,
    private val deadline: Deadline,
    private val reportFailure: () -> Unit,
    private val reportSuccess: () -> Unit = {},
    private val enumerate: ((Int) -> List<String>)? = null,
    private val send: ((String, Int) -> Unit)? = null,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val reportClient: (String, Boolean) -> Unit = { _, _ -> },
    private val reportProcessDeath: (Int, Int) -> Unit = { _, _ -> },
    private val catalog: ClientCatalog = ClientCatalog(userId),
    private val diagnosticDelivery: DiagnosticDeliveryEvidence? = null,
) : AutoCloseable {
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val delivered = ConcurrentHashMap.newKeySet<Int>()
    private val owners = ConcurrentHashMap<Int, Int>()
    private val retryAfter = ConcurrentHashMap<Int, Long>()
    @Volatile private var observersHealthy: Boolean? = true
    val processObservationFailed get() = observersHealthy == false
    private val events = Executors.newScheduledThreadPool(2)
    private val uidObserver = object : UidObserverAdapter() {
        override fun onUidActive(uid: Int) { activeUid(uid) }
        override fun onUidCachedChanged(uid: Int, cached: Boolean) { if (!cached) activeUid(uid) }
    }
    private val processObserver = object : ProcessObserverAdapter() {
        override fun onForegroundActivitiesChanged(pid: Int, uid: Int, foreground: Boolean) { if (foreground) processStarted(pid, uid) }
        override fun onProcessStateChanged(pid: Int, uid: Int, state: Int) { processStarted(pid, uid) }
        override fun onProcessStarted(pid: Int, processUid: Int, packageUid: Int, packageName: String?, processName: String?) { processStarted(pid, packageUid) }
        override fun onProcessDied(pid: Int, uid: Int) {
            processDied(pid)
            if (uid / PER_USER_RANGE == userId) events.execute { reportProcessDeath(uid, pid) }
        }
    }
    fun processDied(pid: Int) { delivered.remove(pid); owners.remove(pid) }
    override fun close() {
        events.shutdown()
        if (!events.awaitTermination(6, TimeUnit.SECONDS)) events.shutdownNow()
    }
    fun processStarted(pid: Int, uid: Int) {
        if (uid / PER_USER_RANGE != userId || clock() < (retryAfter[uid] ?: 0)) return
        owners[pid] = uid
        if (delivered.add(pid)) deliverUid(uid)
    }
    private fun retryUid(uid: Int) {
        retryAfter[uid] = clock() + RETRY_COOLDOWN_MS
        owners.entries.filter { it.value == uid }.forEach { delivered.remove(it.key) }
    }
    private fun activeUid(uid: Int) {
        if (uid / PER_USER_RANGE != userId) return
        events.execute {
            try {
                val processes = deadline.call {
                    val manager = Class.forName("android.app.ActivityManager").getDeclaredMethod("getService").invoke(null)
                    @Suppress("UNCHECKED_CAST")
                    Class.forName("android.app.IActivityManager").getMethod("getRunningAppProcesses")
                        .invoke(manager) as? List<android.app.ActivityManager.RunningAppProcessInfo>
                }
                processes.orEmpty().filter { it.uid == uid }.forEach { processStarted(it.pid, uid) }
            } catch (failure: Exception) {
                android.util.Log.e("TsuyuServer", "Client process lookup failed", failure)
                reportFailure()
            }
        }
    }
    fun start(
        registerUid: () -> Unit = {
            ActivityManagerApis.registerUidObserver(uidObserver, UID_OBSERVER_ACTIVE or UID_OBSERVER_CACHED, -1, null)
        },
        registerProcess: () -> Unit = { ActivityManagerApis.registerProcessObserver(processObserver) },
        installed: () -> List<ClientInstallation> = catalog::installed,
    ) {
        observersHealthy = null
        setupDelivery("UID observation", observer = true, operation = registerUid)
        setupDelivery("Process observation", observer = true, operation = registerProcess)
        if (observersHealthy == null) observersHealthy = true
        setupDelivery("Installed client enumeration") { installed().forEach { deliver(it.name, userId, installation = it) } }
    }

    private fun setupDelivery(name: String, observer: Boolean = false, operation: () -> Unit) {
        try { deadline.call(block = operation) }
        catch (failure: Exception) {
            if (observer) observersHealthy = false
            android.util.Log.e("TsuyuServer", "$name unavailable", failure)
            reportFailure()
        }
    }
    private fun deliverUid(uid: Int) {
        if (uid / PER_USER_RANGE != userId) return
        events.execute {
            try {
                if (enumerate != null) {
                    enumerate.invoke(uid).forEach { deliver(it, uid / PER_USER_RANGE, uid = uid) }
                    return@execute
                }
                deadline.call { catalog.forUid(uid) }.forEach { deliver(it.name, userId, uid = uid, installation = it) }
            } catch (failure: Exception) { retryUid(uid); android.util.Log.e("TsuyuServer", "Client enumeration failed", failure); reportFailure() }
        }
    }
    private fun deliver(name: String, user: Int, attempt: Int = 0, uid: Int? = null, installation: ClientInstallation? = null) {
        val key = "$user:$name"
        if (attempt == 0 && !pending.add(key)) return
        events.execute {
            if (!inFlight.add(key)) {
                pending.remove(key)
                reportClient(name, false)
                return@execute
            }
            val observation = installation?.let { diagnosticDelivery?.start(it) }
            val claimed = AtomicBoolean()
            val abandoned = AtomicBoolean()
            try {
                try {
                    deadline.call(Deadline.Use.DELIVERY) {
                        if (!claimed.compareAndSet(false, true)) return@call
                        try {
                            if (send != null) send.invoke(name, user)
                            else {
                                if (installation != null && !catalog.ownsProvider(installation)) throw ProviderUnavailable("$name.shizuku")
                                ProviderBridge(user).call("$name.shizuku", "sendBinder", Bundle().apply {
                                    putParcelable("moe.shizuku.privileged.api.intent.extra.BINDER", BinderContainer(binder))
                                })
                            }
                            if (observation != null) diagnosticDelivery?.finish(observation, DiagnosticDelivery.OBSERVED)
                            if (abandoned.get()) { reportClient(name, true); deliverySucceeded() }
                        } catch (late: Exception) {
                            if (observation != null) diagnosticDelivery?.finish(observation,
                                if (late is ProviderUnavailable) DiagnosticDelivery.PROVIDER_UNAVAILABLE else DiagnosticDelivery.FAILED)
                            if (abandoned.get()) {
                                if (uid != null) retryUid(uid)
                                reportClient(name, false)
                            }
                            throw late
                        } finally { inFlight.remove(key) }
                    }
                } catch (failure: Exception) {
                    if (claimed.get()) abandoned.set(true)
                    throw failure
                } finally { if (claimed.compareAndSet(false, true)) inFlight.remove(key) }
                pending.remove(key)
                reportClient(name, true)
                deliverySucceeded()
            } catch (missing: ProviderUnavailable) {
                pending.remove(key)
                reportClient(name, false)
            } catch (failure: Exception) {
                if (observation != null) diagnosticDelivery?.finish(observation, DiagnosticDelivery.FAILED, completed = false)
                android.util.Log.e("TsuyuServer", "Client binder delivery failed", failure)
                if (attempt < 2) events.schedule({ deliver(name, user, attempt + 1, uid, installation) }, 1, TimeUnit.SECONDS)
                else {
                    pending.remove(key)
                    if (uid != null) retryUid(uid)
                    reportClient(name, false)
                }
                reportFailure()
            }
        }
    }
    private fun deliverySucceeded() { if (observersHealthy == true) reportSuccess() }

    companion object {
        private const val PER_USER_RANGE = 100_000
        private const val UID_OBSERVER_ACTIVE = 8
        private const val UID_OBSERVER_CACHED = 16
        private const val RETRY_COOLDOWN_MS = 5000
    }
}
