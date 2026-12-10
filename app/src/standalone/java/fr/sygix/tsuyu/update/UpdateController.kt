/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.util.Log
import fr.sygix.tsuyu.start.BoundedIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class UpdatePhase { IDLE, CHECKING, DOWNLOADING, WAITING, INSTALLING }

data class UpdateUi(
    val installed: String = "",
    val offer: Release? = null,
    val checkedAt: Long? = null,
    val result: String? = null,
    val auto: Boolean = false,
    val prereleases: Boolean = false,
    val phase: UpdatePhase = UpdatePhase.IDLE,
) {
    val blocked: Boolean get() = auto && result in setOf(UpdateCause.SERVICE.name, UpdateCause.PREPARATION.name)
}

interface UpdateHost {
    val installed: Long
    val installedVersion: String
    fun boot(): Int
    fun foreground(): Boolean
    fun online(): Boolean
    suspend fun running(): Boolean
    suspend fun prepared(): Boolean
    suspend fun idle(): Boolean
    suspend fun reconcile(session: StagedUpdate): Boolean = false
    suspend fun install(file: File, release: Release, permit: suspend (suspend () -> Boolean) -> Boolean): UpdateCause?
    fun schedule(auto: Boolean)
    fun recheck(delayMs: Long)
}

class UpdateController(
    private val storage: UpdateStorage,
    private val source: ReleaseSource,
    private val files: UpdateFiles,
    private val host: UpdateHost,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: BoundedIo = BoundedIo(),
) {
    private val mutable = MutableStateFlow(UpdateUi(installed = host.installedVersion))
    val state = mutable.asStateFlow()
    private val noticeFlow = MutableStateFlow<String?>(null)
    val notice = noticeFlow.asStateFlow()
    private val mutex = Mutex()
    private val optIn = Mutex()
    private var automaticDownload: Job? = null
    private var startup: Boolean? = null

    private suspend fun startupReady(): Boolean {
        startup?.let { return it }
        val ready = try {
            withTimeout(RECORD_TIMEOUT_MS) {
                val installed = host.installed
                val saved = storage.read()
                val ownUpdate = installed == saved.target && saved.session?.committing != false
                val replaced = saved.observed != null && installed != saved.observed && !ownUpdate
                if (replaced) {
                    storage.update { it.copy(auto = false, pending = null, releases = emptyList(), result = null, observed = installed, target = null, targetVersion = null, noticeShown = true) }
                    host.schedule(false)
                    files.clean(null)
                } else if (saved.observed != installed) storage.update { it.copy(observed = installed) }
                true
            }
        } catch (expired: TimeoutCancellationException) {
            Log.e("Tsuyu", "Update record unavailable; automatic work skipped in this process", expired)
            false
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            Log.e("Tsuyu", "Update record unavailable; automatic work skipped in this process", failure)
            false
        }
        startup = ready
        return ready
    }

    suspend fun load() = mutex.withLock {
        startupReady()
        val session = reconcileSession()
        val saved = storage.update { value ->
            val pending = value.pending?.takeIf { it.code > host.installed && it.boot == host.boot() && File(it.path).exists() && clock() - it.verifiedAt in 0..WAIT_WINDOW_MS }
            val result = if (session == SessionRecovery.COMMIT_UNCONFIRMED) UpdateCause.INSTALL_UNCONFIRMED.name else value.result
            value.copy(pending = pending, result = result)
        }
        files.clean(saved.pending?.let { File(it.path) })
        if (saved.target != null && host.installed >= saved.target && !saved.noticeShown) noticeFlow.value = saved.targetVersion
        publish(saved, UpdatePhase.IDLE)
    }

    suspend fun consumeNotice() = mutex.withLock {
        if (noticeFlow.value == null) return@withLock
        storage.update { it.copy(noticeShown = true, target = null, targetVersion = null) }
        noticeFlow.value = null
    }

    suspend fun check(manual: Boolean) = mutex.withLock {
        val unconfirmed = manual && reconcileSession() == SessionRecovery.COMMIT_UNCONFIRMED
        checkLocked(manual)
        if (unconfirmed) record(UpdateCause.INSTALL_UNCONFIRMED)
    }

    suspend fun serviceConnected() {
        try { withTimeout(15_000) { mutex.withLock { reconcileSession() } } }
        catch (failure: Exception) {
            if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
            Log.w("Tsuyu", "Update recovery after service connection could not finish", failure)
        }
    }

    suspend fun setAuto(enabled: Boolean) = optIn.withLock {
        val cancelledDownload = !enabled && automaticDownload?.isActive == true
        if (!enabled) automaticDownload?.cancel(AutomaticDownloadStopped())
        val saved = withTimeout(RECORD_TIMEOUT_MS) { storage.update { it.copy(auto = enabled) } }
        host.schedule(enabled)
        publish(saved, if (cancelledDownload) UpdatePhase.IDLE else mutable.value.phase)
    }

    suspend fun setPrereleases(enabled: Boolean) {
        publish(storage.update { it.copy(prereleases = enabled) }, mutable.value.phase)
    }

    suspend fun update(): UpdateCause? = mutex.withLock {
        when (reconcileSession()) {
            SessionRecovery.COMMIT_UNCONFIRMED -> return@withLock UpdateCause.INSTALL_UNCONFIRMED.also { record(it) }
            SessionRecovery.CLEANUP_DEFERRED -> return@withLock (preconditions() ?: UpdateCause.BUSY).also { record(it) }
            SessionRecovery.SETTLED -> Unit
        }
        val offer = mutable.value.offer ?: return@withLock UpdateCause.WITHDRAWN
        if (offer.code <= host.installed) return@withLock null
        val cause = preconditions() ?: when (val prepared = prepare(offer)) {
            is Prepared.Failed -> prepared.cause
            is Prepared.Ready -> preconditions()?.also { prepared.file.delete() } ?: install(prepared.file, offer)
        }
        if (cause != null) record(cause)
        cause
    }

    suspend fun automatic() = mutex.withLock {
        if (!startupReady()) return@withLock
        var saved = storage.read()
        if (!saved.auto) return@withLock
        if (reconcileSession() != SessionRecovery.SETTLED) return@withLock
        val pending = saved.pending
        if (pending != null) {
            val release = saved.releases.firstOrNull { it.code == pending.code }
            if (release != null && release.code > host.installed && (saved.prereleases || !release.prerelease)) {
                waitOrInstall(release, File(pending.path), pending)
                return@withLock
            }
            drop(File(pending.path))
        }
        checkLocked(false)
        saved = storage.read()
        if (!saved.auto) return@withLock
        val offer = Releases.offer(saved.releases, host.installed, saved.prereleases) ?: return@withLock
        preconditions()?.let { record(it); return@withLock }
        when (val prepared = prepare(offer, automatic = true)) {
            is Prepared.Failed -> {
                val latest = storage.read()
                if (latest.auto) record(prepared.cause) else publish(latest, UpdatePhase.IDLE)
            }
            is Prepared.Ready -> {
                if (!storage.read().auto) {
                    drop(prepared.file)
                    return@withLock
                }
                val next = Pending(offer.code, offer.version, prepared.file.path, clock(), host.boot())
                storage.update { it.copy(pending = next) }
                waitOrInstall(offer, prepared.file, next)
            }
        }
    }

    private suspend fun waitOrInstall(release: Release, file: File, pending: Pending) {
        if (!storage.read().auto || clock() - pending.verifiedAt !in 0..WAIT_WINDOW_MS || !file.exists() || release.code <= host.installed) {
            drop(file)
            return
        }
        preconditions()?.let { cause ->
            drop(file)
            if (storage.read().auto) record(cause)
            return
        }
        val idle = !host.foreground() && try { host.idle() } catch (cancelled: CancellationException) {
            if (cancelled !is TimeoutCancellationException) throw cancelled
            false
        } catch (failure: Exception) { false }
        if (!idle) {
            mutable.value = mutable.value.copy(phase = UpdatePhase.WAITING)
            host.recheck(IDLE_RECHECK_MS)
            return
        }
        val cause = preconditions() ?: install(file, release, automatic = true)
        if (cause != null) {
            drop(file)
            if (storage.read().auto) record(cause)
        }
    }

    private suspend fun drop(file: File) {
        file.delete()
        publish(storage.update { it.copy(pending = null) }, UpdatePhase.IDLE)
    }

    private enum class SessionRecovery { SETTLED, CLEANUP_DEFERRED, COMMIT_UNCONFIRMED }

    private suspend fun reconcileSession(): SessionRecovery {
        val savedBefore = withTimeout(RECORD_TIMEOUT_MS) { storage.read() }
        val session = savedBefore.session ?: return SessionRecovery.SETTLED
        if (!session.committing && savedBefore.result == UpdateCause.INSTALL_UNCONFIRMED.name) {
            val savedAfter = withTimeout(RECORD_TIMEOUT_MS) {
                storage.update { saved ->
                    if (saved.session == session && saved.result == UpdateCause.INSTALL_UNCONFIRMED.name) saved.copy(result = null) else saved
                }
            }
            if (savedAfter.session == session && savedAfter.result == null) {
                mutable.update { state ->
                    if (state.result == UpdateCause.INSTALL_UNCONFIRMED.name) state.copy(result = null) else state
                }
            }
        }
        val installed = if (session.committing) {
            val status = reconcileCommitTimeout(session.code, { io.call(RECORD_TIMEOUT_MS) { host.installed } }, { session }, host::reconcile) {
                Log.w("Tsuyu", "Update session could not be reconciled", it)
            }
            if (status == UpdateCause.INSTALL_UNCONFIRMED) return SessionRecovery.COMMIT_UNCONFIRMED
            status == null
        } else {
            if (!cleanupPrepared(session)) return SessionRecovery.CLEANUP_DEFERRED
            false
        }
        val saved = storage.update { value ->
            val next = value.copy(session = null)
            when {
                installed -> next.copy(result = null, observed = session.code)
                next.target == session.code -> next.copy(target = null, targetVersion = null, noticeShown = true)
                else -> next
            }
        }
        if (installed && !saved.noticeShown) noticeFlow.value = saved.targetVersion
        return SessionRecovery.SETTLED
    }

    private suspend fun cleanupPrepared(session: StagedUpdate): Boolean = try {
        host.reconcile(session)
    } catch (failure: Exception) {
        if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
        Log.w("Tsuyu", "Prepared update session could not be reconciled", failure)
        false
    }

    private suspend fun preconditions(): UpdateCause? = try {
        when {
            !host.running() -> UpdateCause.SERVICE
            !host.prepared() -> UpdateCause.PREPARATION
            else -> null
        }
    } catch (expired: kotlinx.coroutines.TimeoutCancellationException) {
        android.util.Log.e("Tsuyu", "Update preconditions timed out", expired)
        UpdateCause.SERVICE
    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
    catch (failure: Exception) {
        android.util.Log.e("Tsuyu", "Update preconditions failed", failure)
        UpdateCause.SERVICE
    }

    private sealed interface Prepared {
        data class Ready(val file: File) : Prepared
        data class Failed(val cause: UpdateCause) : Prepared
    }

    private suspend fun prepare(offer: Release, automatic: Boolean = false): Prepared {
        mutable.value = mutable.value.copy(phase = UpdatePhase.DOWNLOADING)
        val fresh = fetch()
        if (fresh is Fetch.Found) {
            val saved = storage.update { it.copy(releases = fresh.releases) }
            if (fresh.releases.none { it == offer } || Releases.offer(fresh.releases, host.installed, saved.prereleases) == null) {
                publish(saved, UpdatePhase.IDLE)
                return Prepared.Failed(UpdateCause.WITHDRAWN)
            }
        } else return Prepared.Failed(if (fresh is Fetch.Failed) fresh.cause else UpdateCause.LIMITED)
        val file = try { io.call(RECORD_TIMEOUT_MS) { files.file(offer) } }
        catch (failure: Exception) {
            if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
            Log.e("Tsuyu", "Update staging file unavailable", failure)
            return Prepared.Failed(UpdateCause.STORAGE)
        }
        val cause = if (automatic) downloadAutomatically(offer, file) else download(offer, file)
        if (cause != null) { file.delete(); return Prepared.Failed(cause) }
        return Prepared.Ready(file)
    }

    private class AutomaticDownloadStopped : CancellationException()

    private suspend fun downloadAutomatically(offer: Release, file: File): UpdateCause? = supervisorScope {
        val transfer = async(start = CoroutineStart.LAZY) { download(offer, file) }
        try {
            val admitted = optIn.withLock {
                if (!withTimeout(RECORD_TIMEOUT_MS) { storage.read().auto }) return@withLock false
                automaticDownload = transfer
                transfer.start()
            }
            if (admitted) transfer.await() else UpdateCause.WITHDRAWN
        } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            when (cancelled) {
                is AutomaticDownloadStopped -> UpdateCause.WITHDRAWN
                is TimeoutCancellationException -> UpdateCause.TIMEOUT
                else -> throw cancelled
            }
        } finally {
            transfer.cancel()
            withContext(NonCancellable) {
                optIn.withLock { if (automaticDownload == transfer) automaticDownload = null }
            }
        }
    }

    private suspend fun download(offer: Release, file: File): UpdateCause? {
        val cancelled = AtomicBoolean(false)
        return try {
            io.call(DOWNLOAD_TIMEOUT_MS, { cancelled.set(true) }) {
                if (cancelled.get()) UpdateCause.WITHDRAWN
                else files.download(offer, file, cancelled::get) ?: files.verify(offer, file, host.installed)
            }
        } catch (expired: TimeoutCancellationException) {
            UpdateCause.TIMEOUT
        } catch (cancelled: CancellationException) {
            file.delete()
            throw cancelled
        } catch (failure: Exception) {
            Log.e("Tsuyu", "Update download failed", failure)
            UpdateCause.NETWORK
        }
    }

    private suspend fun install(file: File, release: Release, automatic: Boolean = false): UpdateCause? {
        mutable.value = mutable.value.copy(phase = UpdatePhase.INSTALLING)
        storage.update { it.copy(target = release.code, targetVersion = release.version, noticeShown = false, pending = null) }
        val cause = try {
            host.install(file, release) { commit ->
                if (automatic) optIn.withLock { withTimeout(RECORD_TIMEOUT_MS) { storage.read().auto } && commit() } else commit()
            }
        } catch (cancelled: CancellationException) {
            if (cancelled !is TimeoutCancellationException) throw cancelled
            UpdateCause.TIMEOUT
        } catch (failure: Exception) {
            Log.e("Tsuyu", "Update installation failed", failure)
            UpdateCause.INSTALLER
        }
        file.delete()
        if (cause != null && cause != UpdateCause.INSTALL_UNCONFIRMED) {
            storage.update { it.copy(target = null, targetVersion = null, noticeShown = true) }
        }
        return cause
    }

    private suspend fun checkLocked(manual: Boolean) {
        val ready = manual || startupReady()
        val saved = storage.read()
        val now = clock()
        if (!manual && (!ready || !due(saved, now) || !host.online())) { publish(saved, UpdatePhase.IDLE); return }
        mutable.value = mutable.value.copy(phase = UpdatePhase.CHECKING)
        val next = when (val fetched = fetch()) {
            is Fetch.Found -> storage.update {
                val offer = Releases.offer(fetched.releases, host.installed, it.prereleases)
                it.copy(releases = fetched.releases, checkedAt = now, result = if (offer == null) UP_TO_DATE else AVAILABLE)
            }
            is Fetch.Limited -> storage.update { it.copy(checkedAt = now, retryAt = fetched.retryAt, result = UpdateCause.LIMITED.name) }
            is Fetch.Failed -> storage.update { it.copy(checkedAt = now, result = fetched.cause.name) }
        }
        publish(next, UpdatePhase.IDLE)
    }

    private suspend fun fetch(): Fetch = try { io.call(FETCH_TIMEOUT_MS) { source.fetch() } }
    catch (cancelled: CancellationException) {
        if (cancelled !is TimeoutCancellationException) throw cancelled
        Fetch.Failed(UpdateCause.TIMEOUT)
    } catch (failure: Exception) {
        Log.e("Tsuyu", "Release check failed", failure)
        Fetch.Failed(if (failure is fr.sygix.tsuyu.start.StartException) UpdateCause.BUSY else UpdateCause.NETWORK)
    }

    private suspend fun record(cause: UpdateCause) = publish(storage.update { it.copy(result = cause.name) }, UpdatePhase.IDLE)

    private fun publish(saved: UpdateSaved, phase: UpdatePhase) {
        mutable.value = UpdateUi(
            installed = host.installedVersion,
            offer = Releases.offer(saved.releases, host.installed, saved.prereleases),
            checkedAt = saved.checkedAt,
            result = saved.result,
            auto = saved.auto,
            prereleases = saved.prereleases,
            phase = if (phase == UpdatePhase.IDLE && saved.pending != null) UpdatePhase.WAITING else phase,
        )
    }

    companion object {
        const val UP_TO_DATE = "UP_TO_DATE"
        const val AVAILABLE = "AVAILABLE"
        const val DAY_MS = 86_400_000L
        const val WAIT_WINDOW_MS = DAY_MS
        const val IDLE_RECHECK_MS = 900_000L
        private const val FETCH_TIMEOUT_MS = 25_000L
        private const val DOWNLOAD_TIMEOUT_MS = 600_000L
        private const val RECORD_TIMEOUT_MS = 5_000L

        fun due(saved: UpdateSaved, now: Long): Boolean {
            val checked = saved.checkedAt
            return (checked == null || checked > now || now - checked >= DAY_MS) && now >= saved.retryAt
        }
    }
}
