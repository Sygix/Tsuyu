/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.*
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.IUpdateCommit
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import fr.sygix.tsuyu.ipc.ManagerContract.Key
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import fr.sygix.tsuyu.ipc.PersistenceWire
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

class ForegroundTracker : Application.ActivityLifecycleCallbacks {
    @Volatile private var started = 0
    val foreground get() = started > 0
    override fun onActivityStarted(activity: Activity) { started++ }
    override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0) }
    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

class AndroidUpdateHost(
    private val context: Context,
    private val coordinator: StartCoordinator,
    private val activation: ActivationPolicy,
    private val server: () -> ITsuyuServer?,
    private val authenticateServer: (Int) -> Unit,
    private val tracker: ForegroundTracker,
    private val storage: UpdateStorage,
    private val io: BoundedIo,
    private val commitIo: BoundedIo,
) : UpdateHost {
    private val info get() = context.packageManager.getPackageInfo(context.packageName, 0)
    override val installed: Long get() = info.longVersionCode
    override val installedVersion: String get() = info.versionName.orEmpty()
    override fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    override fun foreground() = tracker.foreground

    override fun online(): Boolean {
        val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override suspend fun running(): Boolean {
        if (activation.refresh()?.paused != false) return false
        coordinator.refresh()
        return coordinator.state.value.phase == Phase.RUNNING
    }

    override suspend fun prepared(): Boolean {
        val saved = activation.refresh() ?: return false
        if (!saved.enabled || saved.paused) return false
        val binder = server() ?: return false
        return PersistenceWire.fromBundle(io.call(16_000) { binder.persistence }).schedulable
    }

    override suspend fun idle(): Boolean = io.call(5_000) { requireNotNull(server()).isIdle }

    suspend fun settleUpdateBeforePause(target: ITsuyuServer) = settleInstallerCommitBeforePause(storage) { sessionId ->
        io.call(5_000) { target.settleUpdateCommit(sessionId) }
    }

    override suspend fun reconcile(session: StagedUpdate): Boolean {
        val target = server() ?: return false
        return io.call(5_000) { target.reconcileUpdateSession(session.id) }
    }

    override suspend fun install(file: File, release: Release, permit: suspend (suspend () -> Boolean) -> Boolean): UpdateCause? {
        val target = server() ?: return UpdateCause.SERVICE
        val submission = InstallerSubmission()
        val rejected = AtomicReference(UpdateCause.SERVICE)
        val status = CompletableDeferred<Int>()
        val action = "${context.packageName}.UPDATE_RESULT.${UUID.randomUUID()}"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == action) status.complete(intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE))
            }
        }
        val resultIntent = PendingIntent.getBroadcast(context, 0, Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
        try {
            ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                val gate = object : IUpdateCommitGate.Stub() {
                    private fun authenticate() {
                        check(Binder.getCallingUid() == SHELL_UID)
                        authenticateServer(Binder.getCallingPid())
                    }

                    override fun stage(sessionId: Int): Boolean {
                        authenticate()
                        if (!submission.open) return false
                        return runBlocking {
                            withTimeout(5_000) {
                                storage.update { saved ->
                                    check(saved.target == release.code && saved.session == null && sessionId > 0)
                                    saved.copy(session = StagedUpdate(sessionId, release.code))
                                }
                            }
                            submission.open
                        }
                    }

                    override fun commit(operation: IUpdateCommit): Boolean {
                        authenticate()
                        return runBlocking {
                            if (!io.call(5_000) { target.uid == SHELL_UID && target.isReady }) return@runBlocking false
                            if (!io.call(16_000) { PersistenceWire.fromBundle(target.persistence).schedulable }) {
                                rejected.set(UpdateCause.PREPARATION)
                                return@runBlocking false
                            }
                            permit {
                                activation.commitIfEnabled {
                                    if (!submission.open || server()?.asBinder() != target.asBinder() || !target.asBinder().isBinderAlive) false
                                    else submission.handoff(operation, commitIo, storage, release.code) { failure ->
                                        Log.w("Tsuyu", "Update commit handoff did not complete", failure)
                                        if (failure is TimeoutCancellationException) rejected.set(UpdateCause.TIMEOUT)
                                    }
                                }
                            }
                        }
                    }
                }
                val result = try {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                        io.call(180_000, submission::close) { target.installVerifiedUpdate(descriptor, release.size, release.sha256, resultIntent.intentSender, gate) }
                    }
                } catch (failure: Exception) {
                    if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                    submission.close()
                    Log.i("Tsuyu", "Update server returned no installation result", failure)
                    if (submission.operation == null) return when {
                        activation.refresh()?.paused == true -> UpdateCause.SERVICE
                        failure is TimeoutCancellationException -> UpdateCause.TIMEOUT
                        else -> UpdateCause.INSTALLER
                    }
                    null
                }
                val operation = submission.operation ?: return when (result?.getString(Key.INSTALL_STATUS)) {
                    "BLOCKED" -> rejected.get()
                    "DIGEST" -> UpdateCause.DIGEST
                    "TIMEOUT" -> UpdateCause.TIMEOUT
                    else -> UpdateCause.INSTALLER
                }
                val finalStatus = withTimeoutOrNull(60_000) { status.await() } ?: return recoverUnconfirmed(release)
                if (finalStatus == PackageInstaller.STATUS_SUCCESS) return null
                try { io.call(5_000) { operation.abandon() } }
                catch (failure: Exception) {
                    if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                    Log.w("Tsuyu", "Update session no longer available to abandon", failure)
                }
                return UpdateCause.INSTALLER
            } finally { context.unregisterReceiver(receiver) }
        } finally {
            submission.close()
            resultIntent.cancel()
        }
    }

    private suspend fun recoverUnconfirmed(release: Release): UpdateCause? = reconcileCommitTimeout(
        release.code,
        installed = { io.call(5_000) { installed } },
        session = { withTimeout(5_000) { storage.read() }.session },
        reconcile = ::reconcile,
        report = { Log.w("Tsuyu", "Cannot verify the outcome of the update commit", it) },
    )

    override fun schedule(auto: Boolean) {
        val work = WorkManager.getInstance(context)
        if (!auto) {
            work.cancelUniqueWork(PERIODIC)
            work.cancelUniqueWork(RECHECK)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun recheck(delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<UpdateWorker>().setInitialDelay(delayMs, TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(RECHECK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    companion object {
        const val PERIODIC = "tsuyu-update"
        const val RECHECK = "tsuyu-update-recheck"
    }
}

internal class InstallerSubmission {
    private val state = AtomicReference<Any?>(null)
    val open get() = state.get() == null
    val operation get() = state.get() as? IUpdateCommit

    private fun dispatch(operation: IUpdateCommit): Boolean {
        if (!state.compareAndSet(null, operation)) return false
        operation.submit()
        return true
    }

    suspend fun handoff(
        operation: IUpdateCommit,
        io: BoundedIo,
        storage: UpdateStorage,
        code: Long,
        report: (Exception) -> Unit,
    ): Boolean {
        var armed: StagedUpdate? = null
        try {
            withTimeout(5_000) {
                storage.update { saved ->
                    val record = checkNotNull(saved.session)
                    check(record.code == code && !record.committing)
                    saved.copy(session = record.copy(committing = true).also { armed = it })
                }
            }
            return io.call(3_000, ::close) { dispatch(operation) }
        } catch (failure: Exception) {
            if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
            report(failure)
            return this.operation != null
        } finally {
            close()
            val record = armed
            if (this.operation == null && record != null) {
                try {
                    withTimeout(5_000) {
                        storage.update { saved ->
                            if (saved.session == record) saved.copy(session = record.copy(committing = false)) else saved
                        }
                    }
                } catch (failure: Exception) {
                    if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                    report(failure)
                }
            }
        }
    }

    fun close() { state.compareAndSet(null, CLOSED) }

    private companion object { val CLOSED = Any() }
}

internal suspend fun settleInstallerCommitBeforePause(storage: UpdateStorage, settle: suspend (Int) -> Int) = withTimeout(10_000) {
    val session = storage.read().session?.takeIf { it.committing } ?: return@withTimeout
    when (settle(session.id)) {
        ITsuyuServer.UPDATE_COMMIT_REVOKED -> storage.update { saved ->
            if (saved.session == session) saved.copy(session = session.copy(committing = false)) else saved
        }
        ITsuyuServer.UPDATE_COMMIT_SETTLED -> Unit
        else -> error("Cannot verify that the update has reached Android or can no longer be submitted")
    }
    Unit
}

internal suspend fun reconcileCommitTimeout(
    code: Long,
    installed: suspend () -> Long,
    session: suspend () -> StagedUpdate?,
    reconcile: suspend (StagedUpdate) -> Boolean,
    report: (Exception) -> Unit = {},
): UpdateCause? {
    try {
        if (installed() == code) return null
        val recorded = session()
        if (recorded?.code == code && !recorded.committing) return UpdateCause.INSTALLER
        val closed = recorded?.code == code && reconcile(recorded)
        if (installed() == code) return null
        if (closed) return UpdateCause.INSTALLER
    } catch (failure: Exception) {
        if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
        report(failure)
    }
    return UpdateCause.INSTALL_UNCONFIRMED
}

class UpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val updates = (fr.sygix.tsuyu.TsuyuGraph.get(applicationContext).distribution as fr.sygix.tsuyu.distribution.StandaloneDistribution).updates
        updates.load()
        updates.automatic()
        return Result.success()
    }
}
