/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateControllerTest {
    @get:Rule val folder = TemporaryFolder()
    private val hour = 3_600_000L
    private var now = 10 * UpdateController.DAY_MS
    private val release = Release("v0.2.0", "0.2.0", 200099, false, "https://example.org/tsuyu.apk", 4, "b".repeat(64), "https://example.org/v0.2.0")
    private var fetched: Fetch = Fetch.Found(listOf(release))
    private var fetches = 0
    private val storage = object : UpdateStorage {
        var saved = UpdateSaved()
        var readFails = false
        var hangs = false
        override suspend fun read(): UpdateSaved {
            if (hangs) kotlinx.coroutines.awaitCancellation()
            if (readFails) throw java.io.IOException("unreadable")
            return saved
        }
        override suspend fun update(transform: (UpdateSaved) -> UpdateSaved) = transform(saved).also { saved = it }
    }
    private val files = object : UpdateFiles {
        var downloadCause: UpdateCause? = null
        var verifyCause: UpdateCause? = null
        var allocationFails = false
        var downloads = 0
        override fun file(release: Release): File {
            if (allocationFails) throw java.io.IOException("No storage left")
            return File(folder.root, "tsuyu-${release.code}.apk")
        }
        var during: () -> Unit = {}
        override fun download(release: Release, target: File, cancelled: () -> Boolean): UpdateCause? { downloads++; during(); target.writeBytes(ByteArray(4)); return downloadCause }
        override fun verify(release: Release, file: File, installed: Long) = verifyCause
        override fun clean(keep: File?) { folder.root.listFiles()?.filter { it != keep }?.forEach { it.delete() } }
    }
    private val host = object : UpdateHost {
        override var installed = 100099L
        override val installedVersion get() = if (installed == 100099L) "0.1.0" else "0.2.0"
        var bootCount = 1
        var network = true
        var visible = false
        var live = true
        var ready = true
        var quiet = true
        var installResult: UpdateCause? = null
        val installs = mutableListOf<Release>()
        val rechecks = mutableListOf<Long>()
        var scheduled: Boolean? = null
        override fun boot() = bootCount
        override fun foreground() = visible
        override fun online() = network
        override suspend fun running() = live
        var preparedFails = false
        override suspend fun prepared() = if (preparedFails) throw android.os.DeadObjectException() else ready
        override suspend fun idle() = quiet
        var pendingAtCommit: Pending? = Pending(0, "", "", 0, 0)
        var beforeCommit: suspend () -> Unit = {}
        var resolveSession = false
        val reconciled = mutableListOf<StagedUpdate>()
        override suspend fun reconcile(session: StagedUpdate): Boolean { reconciled += session; return live && resolveSession }
        override suspend fun install(file: File, release: Release, permit: suspend (suspend () -> Boolean) -> Boolean): UpdateCause? {
            assertTrue(file.exists())
            beforeCommit()
            val committed = permit { pendingAtCommit = storage.saved.pending; installs += release; true }
            return if (committed) installResult else UpdateCause.SERVICE
        }
        override fun schedule(auto: Boolean) { scheduled = auto }
        override fun recheck(delayMs: Long) { rechecks += delayMs }
    }
    private val direct = object : BoundedIo() {
        override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
    }
    private val controller = UpdateController(storage, { fetches++; fetched }, files, host, { now }, direct)

    @Test fun savedOptOutPreventsSilentDownloadAndCommitEvenWhenReadyAndIdle() = runTest {
        storage.saved = UpdateSaved(auto = true, releases = listOf(release), checkedAt = now)
        controller.load()
        controller.setAuto(false)
        controller.automatic()
        assertFalse(storage.saved.auto)
        assertEquals(0, files.downloads)
        assertTrue(host.installs.isEmpty())
        assertNull(controller.update())
        assertEquals(listOf(release), host.installs)
    }

    @Test fun switchingOffAutomaticUpdatesDuringPreparationPreventsCommit() = runTest {
        storage.saved = UpdateSaved(auto = true, releases = listOf(release), checkedAt = now)
        host.beforeCommit = { controller.setAuto(false) }
        controller.automatic()
        assertEquals(1, files.downloads)
        assertTrue(host.installs.isEmpty())
        assertFalse(storage.saved.auto)
        assertNull(storage.saved.target)
        assertNull(storage.saved.pending)
    }

    @Test fun optOutCancelsAnAdmittedDownloadAndNeverUsesItsOutput() = runTest {
        storage.saved = UpdateSaved(auto = true, releases = listOf(release), checkedAt = now)
        val admitted = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                if (timeout != 600_000L) return block()
                admitted.complete(Unit)
                try { awaitCancellation() } finally { cancel(); cancelled.complete(Unit) }
            }
        }
        val updates = UpdateController(storage, { fetched }, files, host, { now }, io)
        val automatic = async { updates.automatic() }
        admitted.await()
        updates.setAuto(false)
        automatic.await()
        assertTrue(cancelled.isCompleted)
        assertFalse(storage.saved.auto)
        assertTrue(host.installs.isEmpty())
        assertNull(storage.saved.pending)
    }

    @Test fun aPausedServiceDoesNotKeepAPreparedUpdateWaitingForIdle() = runTest {
        val file = files.file(release).apply { writeBytes(ByteArray(4)) }
        storage.saved = UpdateSaved(auto = true, releases = listOf(release), pending = Pending(release.code, release.version, file.path, now, 1))
        host.live = false
        host.quiet = false
        controller.automatic()
        assertFalse(file.exists())
        assertTrue(host.rechecks.isEmpty())
        assertEquals(UpdateCause.SERVICE.name, storage.saved.result)
        assertNull(storage.saved.pending)
    }

    @Test fun uncertainSubmissionKeepsTheTargetAndReconcilesAReplacementWithoutRetry() = runTest {
        val session = StagedUpdate(42, release.code, committing = true)
        storage.saved = UpdateSaved(auto = true, observed = host.installed, releases = listOf(release), checkedAt = now)
        controller.load()
        host.beforeCommit = { storage.update { it.copy(session = session) } }
        host.installResult = UpdateCause.INSTALL_UNCONFIRMED
        assertEquals(UpdateCause.INSTALL_UNCONFIRMED, controller.update())
        assertEquals(release.code, storage.saved.target)
        assertEquals(UpdateCause.INSTALL_UNCONFIRMED, controller.update())
        assertEquals(listOf(release), host.installs)
        assertEquals(listOf(session), host.reconciled)
        host.installed = release.code
        val restarted = UpdateController(storage, { fetched }, files, host, { now }, direct)
        restarted.load()
        assertEquals(release.version, restarted.notice.value)
        assertTrue(storage.saved.auto)
        assertNull(storage.saved.session)
    }

    @Test fun shellDeathAfterAcceptingTheSubmissionDoesNotEraseTheAttempt() = runTest {
        storage.saved = UpdateSaved(session = StagedUpdate(42, release.code))
        val submission = InstallerSubmission()
        var accepted = false
        val operation = object : fr.sygix.tsuyu.ipc.IUpdateCommit.Stub() {
            override fun submit() { accepted = true; throw android.os.DeadObjectException() }
            override fun abandon() = error("Must not abandon an uncertain submission")
        }
        val errors = mutableListOf<Exception>()
        assertTrue(submission.handoff(operation, direct, storage, release.code, errors::add))
        assertTrue(accepted)
        assertSame(operation, submission.operation)
        assertTrue(errors.single() is android.os.DeadObjectException)
        assertTrue(storage.saved.session!!.committing)
    }

    @Test fun stalledCommitReplyReleasesStopWithoutDiscardingTheAcceptedReplacement() = runTest {
        val persistence = FakePersistenceStorage(enabled = true)
        val policy = ActivationPolicy(persistence)
        storage.saved = UpdateSaved(session = StagedUpdate(42, release.code))
        val accepted = CompletableDeferred<Unit>()
        val operation = object : fr.sygix.tsuyu.ipc.IUpdateCommit.Stub() {
            override fun submit() { accepted.complete(Unit) }
            override fun abandon() = error("Commit may have reached Android")
        }
        val stalled = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = withTimeout(timeout) {
                block()
                try { awaitCancellation() } finally { cancel() }
            }
        }
        val submission = InstallerSubmission()
        val install = async { policy.commitIfEnabled { submission.handoff(operation, stalled, storage, release.code) {} } }
        accepted.await()
        val stop = async {
            policy.pause(beforeSave = {
                settleInstallerCommitBeforePause(storage) { id ->
                    assertEquals(42, id)
                    assertTrue(accepted.isCompleted)
                    ITsuyuServer.UPDATE_COMMIT_SETTLED
                }
            })
        }
        runCurrent()
        assertFalse(persistence.read().paused)
        advanceTimeBy(3_001)
        runCurrent()
        assertTrue(stop.isCompleted)
        stop.await()
        assertTrue(install.await())
        assertSame(operation, submission.operation)
        assertTrue(storage.saved.session!!.committing)
        assertTrue(persistence.read().paused)
        val replacement = ActivationPolicy(persistence)
        assertNull(replacement.activate(persistence.read().generation) { error("Replacement restarted while paused") })
    }

    @Test fun aTimedOutQueuedCommitCannotDispatchAfterStopSavesThePause() = runTest {
        val persistence = FakePersistenceStorage(enabled = true)
        val policy = ActivationPolicy(persistence)
        val staged = StagedUpdate(42, release.code)
        storage.saved = UpdateSaved(session = staged)
        val queued = CompletableDeferred<() -> Any?>()
        val stalled = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = withTimeout(timeout) {
                queued.complete { block() }
                try { awaitCancellation() } finally { cancel() }
            }
        }
        val operation = object : fr.sygix.tsuyu.ipc.IUpdateCommit.Stub() {
            override fun submit() = error("Late queued commit was dispatched")
            override fun abandon() = Unit
        }
        val submission = InstallerSubmission()
        val install = async { policy.commitIfEnabled { submission.handoff(operation, stalled, storage, release.code) {} } }
        val dispatch = queued.await()
        val stop = async { policy.pause() }
        advanceTimeBy(3_001)
        runCurrent()
        assertTrue(stop.isCompleted)
        stop.await()
        assertFalse(install.await())
        assertTrue(persistence.read().paused)
        assertEquals(false, dispatch())
        assertNull(submission.operation)
        assertEquals(staged, storage.saved.session)
        assertFalse(policy.commitIfEnabled { error("A new commit started while paused") })
    }

    @Test fun pauseIsNotSavedUntilTheServerRevokesAnUnsubmittedCommit() = runTest {
        val persistence = FakePersistenceStorage(enabled = true)
        val policy = ActivationPolicy(persistence)
        val staged = StagedUpdate(42, release.code)
        storage.saved = UpdateSaved(session = staged.copy(committing = true))
        var result = ITsuyuServer.UPDATE_COMMIT_UNVERIFIED
        suspend fun stop() = policy.pause(beforeSave = {
            settleInstallerCommitBeforePause(storage) { id ->
                assertEquals(42, id)
                assertFalse(persistence.read().paused)
                result
            }
        })
        assertTrue(runCatching { stop() }.exceptionOrNull() is IllegalStateException)
        assertFalse(persistence.read().paused)
        assertTrue(storage.saved.session!!.committing)
        result = ITsuyuServer.UPDATE_COMMIT_REVOKED
        stop()
        assertTrue(persistence.read().paused)
        assertEquals(staged, storage.saved.session)
    }

    @Test fun aCommitDeadlineReconcilesUnsealedRefusalsWithoutAbandoningUnknownSubmissions() = runTest {
        val session = StagedUpdate(42, release.code, committing = true)
        suspend fun reconcile() = reconcileCommitTimeout(release.code, { host.installed }, { session }, host::reconcile)
        assertEquals(UpdateCause.INSTALL_UNCONFIRMED, reconcile())
        host.resolveSession = true
        assertEquals(UpdateCause.INSTALLER, reconcile())
        assertEquals(listOf(session, session), host.reconciled)
        host.installed = release.code
        assertNull(reconcile())
        assertEquals(2, host.reconciled.size)
    }

    @Test fun unavailableInstalledVersionAfterSubmissionKeepsTheDurableTarget() = runTest {
        val session = StagedUpdate(42, release.code, committing = true)
        storage.saved = UpdateSaved(releases = listOf(release))
        controller.load()
        host.beforeCommit = {
            storage.update { it.copy(session = session) }
            host.installResult = reconcileCommitTimeout(release.code, { throw IllegalStateException("Package manager unavailable") },
                { session }, { error("Could not verify the installed version") })
        }
        assertEquals(UpdateCause.INSTALL_UNCONFIRMED, controller.update())
        assertEquals(release.code, storage.saved.target)
        assertEquals(session, storage.saved.session)
    }

    @Test fun earlyReconnectNoticeCanBeConsumedBeforeHomeLoadsWithoutLosingOptIn() = runTest {
        val session = StagedUpdate(42, release.code, committing = true)
        storage.saved = UpdateSaved(auto = true, observed = host.installed, target = release.code, targetVersion = release.version,
            noticeShown = false, session = session)
        host.installed = release.code
        controller.serviceConnected()
        assertEquals(release.version, controller.notice.value)
        controller.consumeNotice()
        controller.load()
        assertTrue(storage.saved.auto)
        assertNull(controller.notice.value)
        assertEquals(release.code, storage.saved.observed)
    }

    @Test fun aBrokenDownloadIsShownAndNeverInstalled() = runTest {
        controller.check(manual = true)
        files.during = {
            files.file(release).writeBytes(ByteArray(2))
            throw java.io.IOException("Storage removed")
        }
        assertEquals(UpdateCause.NETWORK, controller.update())
        assertEquals(UpdateCause.NETWORK.name, controller.state.value.result)
        assertEquals(UpdatePhase.IDLE, controller.state.value.phase)
        assertTrue(host.installs.isEmpty())
        assertFalse(files.file(release).exists())
    }

    @Test fun storageFailureReturnsToIdleAndLeavesTheUpdateRetryable() = runTest {
        storage.saved = UpdateSaved(releases = listOf(release))
        controller.load()
        files.allocationFails = true
        assertEquals(UpdateCause.STORAGE, controller.update())
        assertEquals(UpdatePhase.IDLE, controller.state.value.phase)
        assertEquals(UpdateCause.STORAGE.name, controller.state.value.result)
        assertTrue(host.installs.isEmpty())
        files.allocationFails = false
        assertNull(controller.update())
        assertEquals(listOf(release), host.installs)
    }

    @Test fun aPreparedSessionWithNoReplyIsReconciledBeforeADifferentAttempt() = runTest {
        val staged = StagedUpdate(42, release.code)
        storage.saved = UpdateSaved(observed = host.installed, releases = listOf(release), target = release.code,
            targetVersion = release.version, noticeShown = false, session = staged)
        val recovered = UpdateController(storage, { fetched }, files, host, { now }, direct)
        recovered.load()
        assertEquals(UpdateCause.BUSY, recovered.update())
        assertTrue(host.installs.isEmpty())
        assertEquals(staged, storage.saved.session)
        host.resolveSession = true
        assertNull(recovered.update())
        assertNull(storage.saved.session)
        assertEquals(listOf(release), host.installs)
    }

    @Test fun deferredCleanupWhilePausedPreservesTheCheckResultAndRecoversOnReconnect() = runTest {
        val staged = StagedUpdate(42, release.code)
        storage.saved = UpdateSaved(observed = host.installed, target = release.code, session = staged, result = UpdateCause.INSTALL_UNCONFIRMED.name)
        host.live = false
        controller.load()
        assertNull(controller.state.value.result)
        controller.check(manual = true)
        assertEquals(UpdateController.AVAILABLE, controller.state.value.result)
        assertEquals(now, controller.state.value.checkedAt)
        assertEquals(staged, storage.saved.session)
        val screen = UpdateViewModel.present(controller.state.value, running = false, wanted = "update-check")
        assertEquals(fr.sygix.tsuyu.R.string.update_start_service, screen.body)
        assertEquals("update-check", screen.focus)
        assertFalse(screen.controls.single { it.id == "update-install" }.enabled)
        host.live = true
        host.resolveSession = true
        controller.serviceConnected()
        assertNull(storage.saved.session)
        assertNull(storage.saved.target)
        assertEquals(UpdateController.AVAILABLE, storage.saved.result)
        assertTrue(host.installs.isEmpty())
    }

    @Test fun aManualCheckStillShowsAnUncertainCommitWhenTheServiceIsStopped() = runTest {
        val staged = StagedUpdate(42, release.code, committing = true)
        storage.saved = UpdateSaved(observed = host.installed, target = release.code, session = staged)
        host.live = false
        controller.check(manual = true)
        assertEquals(now, controller.state.value.checkedAt)
        assertEquals(UpdateCause.INSTALL_UNCONFIRMED.name, controller.state.value.result)
        assertEquals(staged, storage.saved.session)
    }

    @Test fun cleanupOnFirstConnectionClearsTheOldWarningForAnUnsubmittedSession() = runTest {
        val staged = StagedUpdate(42, release.code)
        storage.saved = UpdateSaved(observed = host.installed, releases = listOf(release), target = release.code,
            session = staged, result = UpdateCause.INSTALL_UNCONFIRMED.name)
        host.resolveSession = true
        controller.serviceConnected()
        controller.load()
        assertEquals(listOf(staged), host.reconciled)
        assertNull(storage.saved.session)
        assertNull(storage.saved.result)
        assertNull(controller.state.value.result)
        assertEquals(fr.sygix.tsuyu.R.string.update_start_service,
            UpdateViewModel.present(controller.state.value, running = false, wanted = null).body)
    }

    @Test fun replacementOutsideTheUpdaterTurnsAutomaticUpdatingOffBeforeAnyWork() = runTest {
        storage.saved = UpdateSaved(auto = true, observed = 100099, releases = listOf(release.copy(code = 300099, version = "0.3.0")), checkedAt = 0,
            pending = Pending(300099, "0.3.0", File(folder.root, "stale.apk").path, now, 1), result = UpdateController.AVAILABLE, target = 300099, targetVersion = "0.3.0", noticeShown = false)
        File(folder.root, "stale.apk").writeBytes(ByteArray(1))
        host.installed = 200099
        controller.automatic()
        assertFalse(storage.saved.auto)
        assertTrue(storage.saved.releases.isEmpty())
        assertEquals(200099L, storage.saved.observed)
        assertEquals(false, host.scheduled)
        assertEquals(0, fetches)
        assertEquals(0, files.downloads)
        assertTrue(folder.root.listFiles().isNullOrEmpty())
        assertFalse(controller.state.value.auto)
        assertNull(storage.saved.pending)
        assertNull(storage.saved.result)
        assertNull(storage.saved.target)
        assertTrue(storage.saved.noticeShown)
        controller.load()
        assertNull(controller.notice.value)
    }

    @Test fun updaterInstallUnchangedVersionAndFirstObservationKeepTheSetting() = runTest {
        storage.saved = UpdateSaved(auto = true, observed = 100099, target = 200099, targetVersion = "0.2.0", noticeShown = false)
        host.installed = 200099
        controller.load()
        assertTrue(storage.saved.auto)
        assertEquals(200099L, storage.saved.observed)
        assertEquals("0.2.0", controller.notice.value)
        val restarted = UpdateController(storage, { fetches++; fetched }, files, host, { now }, direct)
        restarted.load()
        assertTrue(storage.saved.auto)
        storage.saved = UpdateSaved(auto = true)
        val firstRelease = UpdateController(storage, { fetches++; fetched }, files, host, { now }, direct)
        firstRelease.load()
        assertTrue(storage.saved.auto)
        assertEquals(200099L, storage.saved.observed)
        assertNull(host.scheduled)
    }

    @Test fun timedOutRecordSkipsAutomaticWorkForTheProcess() = runTest {
        storage.saved = UpdateSaved(auto = true, observed = 100099, releases = listOf(release), checkedAt = now)
        storage.hangs = true
        controller.automatic()
        storage.hangs = false
        controller.automatic()
        assertEquals(0, fetches)
        assertEquals(0, files.downloads)
        assertTrue(storage.saved.auto)
    }

    @Test fun unreadableRecordSkipsAutomaticWorkButKeepsManualChecks() = runTest {
        storage.saved = UpdateSaved(auto = true, observed = 100099, releases = listOf(release), checkedAt = now)
        storage.readFails = true
        controller.automatic()
        storage.readFails = false
        controller.automatic()
        controller.check(manual = false)
        assertEquals(0, fetches)
        assertEquals(0, files.downloads)
        controller.check(manual = true)
        assertEquals(1, fetches)
    }

    @Test fun automaticChecksRespectTheDailyAndRetryGatesWhileManualChecksAlwaysRun() = runTest {
        controller.check(manual = false)
        assertEquals(1, fetches)
        assertEquals("0.2.0", controller.state.value.offer?.version)
        now += hour
        controller.check(manual = false)
        assertEquals(1, fetches)
        fetched = Fetch.Limited(now + 30 * hour)
        controller.check(manual = true)
        assertEquals(2, fetches)
        now += 25 * hour
        controller.check(manual = false)
        assertEquals(2, fetches)
        now += 6 * hour
        fetched = Fetch.Found(listOf(release))
        controller.check(manual = false)
        assertEquals(3, fetches)
        assertTrue(UpdateController.due(UpdateSaved(checkedAt = now + hour), now))
    }

    @Test fun aLimitAnnouncedOnlyByRetryAfterBlocksAutomaticChecksButNotManualOnes() = runTest {
        val transport = ScriptedTransport(
            Answer(403, headers = mapOf("X-RateLimit-Remaining" to "12", "Retry-After" to "7200")),
            Answer(500),
            Answer(body = "[]".byteInputStream()),
        )
        val limited = UpdateController(storage, GitHubReleases("Tsuyu", { now }, transport.client), files, host, { now }, direct)
        val retryAt = now + 2 * hour
        limited.check(manual = false)
        assertEquals("LIMITED", limited.state.value.result)
        assertEquals(retryAt, storage.saved.retryAt)
        storage.saved = storage.saved.copy(checkedAt = null)
        now = retryAt - 1
        limited.check(manual = false)
        assertEquals(1, transport.sent.size)
        limited.check(manual = true)
        assertEquals(2, transport.sent.size)
        storage.saved = storage.saved.copy(checkedAt = null)
        now = retryAt
        limited.check(manual = false)
        assertEquals(3, transport.sent.size)
    }

    @Test fun aLimitedAutomaticCheckSendsNothingMoreAndKeepsTheOffer() = runTest {
        for (retryAt in listOf(now, now + hour)) {
            storage.saved = UpdateSaved(auto = true, releases = listOf(release))
            fetched = Fetch.Limited(retryAt)
            fetches = 0
            controller.automatic()
            assertEquals(1, fetches)
            assertEquals(retryAt, storage.saved.retryAt)
            assertEquals("LIMITED", controller.state.value.result)
            assertEquals(release, controller.state.value.offer)
        }
    }

    @Test fun aLimitOnTheReadBeforeAnAutomaticDownloadBlocksTheNextOneButNotAManualUpdate() = runTest {
        val retryAt = now + 2 * hour
        storage.saved = UpdateSaved(auto = true, releases = listOf(release), checkedAt = now)
        fetched = Fetch.Limited(retryAt)
        controller.automatic()
        assertEquals(1, fetches)
        assertEquals(retryAt, storage.saved.retryAt)
        assertEquals("LIMITED", controller.state.value.result)
        assertEquals(release, controller.state.value.offer)
        now = retryAt - 1
        controller.automatic()
        assertEquals(1, fetches)
        val later = retryAt + hour
        fetched = Fetch.Limited(later)
        assertEquals(UpdateCause.LIMITED, controller.update())
        assertEquals(2, fetches)
        assertEquals(later, storage.saved.retryAt)
        now = later
        fetched = Fetch.Found(listOf(release))
        controller.automatic()
        assertEquals(3, fetches)
        assertEquals(0L, storage.saved.retryAt)
        assertEquals(listOf(release), host.installs)
    }

    @Test fun aSuccessfulManualCheckEndsTheLimitForAutomaticDownloads() = runTest {
        storage.saved = UpdateSaved(auto = true)
        fetched = Fetch.Limited(now + 2 * hour)
        controller.automatic()
        fetched = Fetch.Found(listOf(release))
        controller.check(manual = true)
        controller.automatic()
        assertEquals(listOf(release), host.installs)
    }

    @Test fun anAutomaticCheckThatFailsSendsNothingMoreAndKeepsTheOffer() = runTest {
        storage.saved = UpdateSaved(auto = true, releases = listOf(release))
        fetched = Fetch.Failed(UpdateCause.NETWORK)
        controller.automatic()
        assertEquals(1, fetches)
        assertEquals(0, files.downloads)
        assertEquals("NETWORK", controller.state.value.result)
        assertEquals(release, controller.state.value.offer)
    }

    @Test fun aStoredRetryTimeMoreThanADayAwayDoesNotBlockAutomaticChecks() {
        val day = UpdateController.DAY_MS
        assertFalse(UpdateController.due(UpdateSaved(retryAt = now + day), now))
        assertTrue(UpdateController.due(UpdateSaved(retryAt = now + day + 1), now))
        assertTrue(UpdateController.due(UpdateSaved(retryAt = Long.MAX_VALUE), now))
        assertFalse(UpdateController.due(UpdateSaved(checkedAt = now - hour, retryAt = Long.MAX_VALUE), now))
    }

    @Test fun failedCheckKeepsTheKnownOfferAndRecordsItsCause() = runTest {
        controller.check(manual = true)
        fetched = Fetch.Failed(UpdateCause.NETWORK)
        controller.check(manual = true)
        assertEquals("0.2.0", controller.state.value.offer?.version)
        assertEquals("NETWORK", controller.state.value.result)
    }

    @Test fun prereleasesAreOfferedOnlyAfterOptIn() = runTest {
        val beta = release.copy(tag = "v0.3.0-beta.1", version = "0.3.0-beta.1", code = 300031, prerelease = true)
        fetched = Fetch.Found(listOf(release, beta))
        controller.check(manual = true)
        assertEquals("0.2.0", controller.state.value.offer?.version)
        controller.setPrereleases(true)
        assertEquals(1, fetches)
        assertEquals("0.3.0-beta.1", controller.state.value.offer?.version)
    }

    @Test fun manualUpdateNeedsARunningPreparedServiceBeforeDownloading() = runTest {
        controller.check(manual = true)
        host.live = false
        assertEquals(UpdateCause.SERVICE, controller.update())
        host.live = true
        host.ready = false
        assertEquals(UpdateCause.PREPARATION, controller.update())
        assertEquals(0, files.downloads)
        assertTrue(host.installs.isEmpty())
    }

    @Test fun serviceDyingDuringPreconditionsIsReportedInsteadOfEscaping() = runTest {
        controller.check(manual = true)
        host.preparedFails = true
        assertEquals(UpdateCause.SERVICE, controller.update())
        assertEquals(0, files.downloads)
        assertTrue(host.installs.isEmpty())
    }

    @Test fun withdrawnOrNonConformingReleaseIsNeverInstalled() = runTest {
        controller.check(manual = true)
        fetched = Fetch.Found(emptyList())
        assertEquals(UpdateCause.WITHDRAWN, controller.update())
        assertEquals(0, files.downloads)
        fetched = Fetch.Found(listOf(release))
        controller.check(manual = true)
        files.verifyCause = UpdateCause.DIGEST
        assertEquals(UpdateCause.DIGEST, controller.update())
        assertFalse(files.file(release).exists())
        assertEquals("DIGEST", controller.state.value.result)
        assertTrue(host.installs.isEmpty())
    }

    @Test fun successfulInstallShowsTheNoticeOnceInTheNewVersion() = runTest {
        controller.check(manual = true)
        assertNull(controller.update())
        assertEquals(listOf(release), host.installs)
        assertFalse(files.file(release).exists())
        host.installed = 200099
        val restarted = UpdateController(storage, { fetched }, files, host, { now }, direct)
        restarted.load()
        assertEquals("0.2.0", restarted.notice.value)
        assertNull(restarted.state.value.offer)
        restarted.consumeNotice()
        assertNull(restarted.notice.value)
        val again = UpdateController(storage, { fetched }, files, host, { now }, direct)
        again.load()
        assertNull(again.notice.value)
    }

    @Test fun failedInstallLeavesNoNoticeAndRecordsTheInstallerCause() = runTest {
        controller.check(manual = true)
        host.installResult = UpdateCause.INSTALLER
        assertEquals(UpdateCause.INSTALLER, controller.update())
        assertEquals("INSTALLER", storage.saved.result)
        assertNull(storage.saved.target)
    }

    @Test fun silentUpdateWaitsForIdleThenDropsTheFileAfterItsWindow() = runTest {
        controller.setAuto(true)
        assertEquals(true, host.scheduled)
        host.quiet = false
        controller.automatic()
        assertTrue(host.installs.isEmpty())
        assertEquals(listOf(UpdateController.IDLE_RECHECK_MS), host.rechecks)
        assertEquals(UpdatePhase.WAITING, controller.state.value.phase)
        assertTrue(files.file(release).exists())
        now += 2 * hour
        host.visible = true
        host.quiet = true
        controller.automatic()
        assertTrue(host.installs.isEmpty())
        assertEquals(1, files.downloads)
        now += UpdateController.DAY_MS
        host.visible = false
        controller.automatic()
        assertTrue(host.installs.isEmpty())
        assertNull(storage.saved.pending)
        assertFalse(files.file(release).exists())
    }

    @Test fun silentUpdateInstallsWhenIdleAndDoesNothingWhileDisabled() = runTest {
        controller.automatic()
        assertEquals(0, fetches)
        controller.setAuto(true)
        controller.automatic()
        assertEquals(listOf(release), host.installs)
        controller.setAuto(false)
        assertEquals(false, host.scheduled)
    }

    @Test fun silentUpdateRecordsALostPrerequisiteWithoutDownloading() = runTest {
        controller.setAuto(true)
        host.ready = false
        controller.automatic()
        assertEquals(0, files.downloads)
        assertEquals("PREPARATION", storage.saved.result)
    }

    @Test fun pendingFileIsDiscardedAfterARebootAndUnknownFilesAreCleaned() = runTest {
        controller.setAuto(true)
        host.quiet = false
        controller.automatic()
        val stray = File(folder.root, "partial.apk").apply { writeBytes(ByteArray(1)) }
        host.bootCount = 2
        controller.load()
        assertNull(storage.saved.pending)
        assertFalse(files.file(release).exists())
        assertFalse(stray.exists())
    }

    @Test fun committedSilentUpdateIsNeverRetriedByTheNewVersion() = runTest {
        controller.setAuto(true)
        host.quiet = false
        controller.automatic()
        assertNotNull(storage.saved.pending)
        host.quiet = true
        now += hour
        controller.automatic()
        assertEquals(listOf(release), host.installs)
        assertNull(host.pendingAtCommit)
        storage.saved = storage.saved.copy(pending = Pending(release.code, release.version, files.file(release).apply { writeBytes(ByteArray(4)) }.path, now, 1))
        host.installed = release.code
        val restarted = UpdateController(storage, { fetched }, files, host, { now }, direct)
        restarted.load()
        assertNull(storage.saved.pending)
        restarted.automatic()
        assertEquals(1, host.installs.size)
        assertFalse(files.file(release).exists())
    }

    @Test fun manualUpdateReReadsPreconditionsAfterTheDownload() = runTest {
        controller.check(manual = true)
        files.during = { host.live = false }
        assertEquals(UpdateCause.SERVICE, controller.update())
        assertTrue(host.installs.isEmpty())
        assertFalse(files.file(release).exists())
    }

    @Test fun pendingPrereleaseIsDroppedAfterOptOutAndOfflineAutomaticChecksWait() = runTest {
        val beta = release.copy(tag = "v0.3.0-beta.1", version = "0.3.0-beta.1", code = 300031, prerelease = true)
        fetched = Fetch.Found(listOf(beta))
        controller.setPrereleases(true)
        controller.setAuto(true)
        host.quiet = false
        controller.automatic()
        assertNotNull(storage.saved.pending)
        controller.setPrereleases(false)
        host.quiet = true
        controller.automatic()
        assertTrue(host.installs.isEmpty())
        assertNull(storage.saved.pending)
        host.network = false
        now += 2 * UpdateController.DAY_MS
        val before = fetches
        controller.check(manual = false)
        assertEquals(before, fetches)
        controller.check(manual = true)
        assertEquals(before + 1, fetches)
    }

    @Test fun togglesApplyWhileAnOperationHoldsTheController() = runTest {
        controller.check(manual = true)
        files.during = { kotlinx.coroutines.runBlocking { controller.setAuto(true) } }
        controller.update()
        assertTrue(storage.saved.auto)
        assertTrue(controller.state.value.blocked.not())
    }

    @Test fun anyStandaloneWriteClearsTheStoreCleanupMarker() = runTest {
        val data = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { folder.newFile("updates.preferences_pb") })
        val marker = androidx.datastore.preferences.core.booleanPreferencesKey("store_cleanup_done")
        data.edit { it[marker] = true }
        UpdateStore(data).update { it.copy(observed = 300299) }
        assertNull(data.data.first()[marker])
        assertEquals(300299L, UpdateStore(data).read().observed)
    }
}
