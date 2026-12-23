/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Context
import android.os.DeadObjectException
import android.os.SystemClock
import android.util.Log
import fr.sygix.tsuyu.access.ConsentStorage
import fr.sygix.tsuyu.applications.ClientFeed
import fr.sygix.tsuyu.applications.ClientSnapshotReader
import fr.sygix.tsuyu.applications.ClientsState
import fr.sygix.tsuyu.applications.installedApp
import fr.sygix.tsuyu.applications.packageChanges
import fr.sygix.tsuyu.discovery.CatalogStore
import fr.sygix.tsuyu.discovery.Catalogs
import fr.sygix.tsuyu.discovery.GitHubCatalog
import fr.sygix.tsuyu.distribution.Distribution
import fr.sygix.tsuyu.distribution.createDistribution
import fr.sygix.tsuyu.ipc.ConsentEnd
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.KeyRefreshRunner
import fr.sygix.tsuyu.persistence.KeyRefreshWorker
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.persistence.PersistenceStore
import fr.sygix.tsuyu.persistence.RestartEvents
import fr.sygix.tsuyu.persistence.RestartRunner
import fr.sygix.tsuyu.start.*
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

class TsuyuGraph private constructor(private val context: Context) {
    val consent = ConsentStorage(context)
    val persistence = PersistenceStore(context)
    val activation = ActivationPolicy(persistence) { Log.e("Tsuyu", "Automatic activation policy unavailable", it) }
    val requestEnded = MutableSharedFlow<ConsentEnd>(extraBufferCapacity = 16)
    val accessRevision = MutableStateFlow(0L)
    internal val clients = MutableStateFlow<ClientsState>(ClientsState.Loading)
    val compatibility = MutableStateFlow(true)
    val broker = ServerBroker(context)
    val settings = AndroidSettings(context)
    internal val io = BoundedIo(threads = 4, queue = 4)
    internal fun screenIo() = BoundedIo()
    internal fun clientFeed(io: BoundedIo) = ClientFeed(
        clients, broker.server, merge(packageChanges(context), accessRevision.drop(1).map { }),
        ClientSnapshotReader(context.packageManager::installedApp)::read, io,
    )
    internal val updateIo = BoundedIo()
    internal val updateCommitIo = BoundedIo()
    private val workerIo = BoundedIo()
    val coordinator = StartCoordinator(settings, ServerReadiness(io) {
        val server = broker.server.value
        try {
            when {
                server == null || !server.asBinder().isBinderAlive -> ServerStatus.ABSENT
                server.uid != SHELL_UID -> throw StartException(Failure.LAUNCH)
                server.isReady -> ServerStatus.READY
                else -> ServerStatus.PENDING
            }
        } catch (gone: DeadObjectException) {
            Log.w("Tsuyu", "Server died during status check", gone)
            ServerStatus.ABSENT
        }
    }, AuthorizationRecordingLauncher(LocalAdbLauncher(context, broker, io)) {
        persistence.keyRefreshed(KeyRefreshOutcome.CURRENT)
    }, io) { failure -> Log.e("Tsuyu", "Startup operation failed", failure) }
    private val shutdown = ServerShutdown(io) { broker.server.value }
    suspend fun stopReplacedServer() = shutdown.stop()
    private suspend fun scheduleKeyRefresh() = activation.scheduleIfEnabled { KeyRefreshWorker.schedule(context, it) }
    val persistenceController = PersistenceController(persistence, coordinator, { broker.server.value }, io,
        scheduleKeyRefresh = ::scheduleKeyRefresh,
        renewKey = { awaiting -> LocalAdbClient(context, io).renewKey(awaiting) },
        cancelKeyRefresh = { KeyRefreshWorker.cancel(context) },
        activation = activation,
        currentEvent = { RestartEvents.now(context, it) },
    )
    internal val restartRunner = RestartRunner(persistence, coordinator, settings, SystemClock::elapsedRealtime, workerIo)
    internal val keyRefreshRunner = KeyRefreshRunner(persistence, settings, LocalAdbClient(context, workerIo)::refreshKey, workerIo, report = { Log.e("Tsuyu", "ADB key refresh failed", it) })
    internal val catalogStore by lazy { CatalogStore(context) }
    internal val lostSettings by lazy {
        LostSettings(mapOf(
            LostSetting.AUTHORIZATIONS to consent.loss, LostSetting.STARTUP to persistence.loss, LostSetting.SOURCES to catalogStore.loss,
        )) { Log.e("Tsuyu", "Lost setting record unavailable", it) }
    }
    internal val catalogs by lazy { Catalogs(catalogStore, GitHubCatalog(), scope + Dispatchers.Main.immediate) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default +
        CoroutineExceptionHandler { _, failure -> Log.e("Tsuyu", "Background operation failed", failure) })
    val manualService = ManualService(coordinator, activation, broker.server, shutdown, scope, io,
        onPause = { KeyRefreshWorker.cancel(context) },
        onResume = ::scheduleKeyRefresh,
        report = { Log.e("Tsuyu", "Manual service operation failed", it) },
        settleUpdateBeforePause = { distribution.settleUpdateBeforePause(it) },
        recovered = { persistenceController.recovered() },
    )
    init {
        scope.launch {
            attempt { scheduleKeyRefresh() }.onFailure {
                Log.e("Tsuyu", if (it is TimeoutCancellationException) "ADB key refresh scheduling timed out" else "ADB key refresh scheduling failed", it)
            }
        }
    }
    val distribution: Distribution = createDistribution(context, this)
    companion object {
        @Volatile private var graph: TsuyuGraph? = null
        fun get(context: Context): TsuyuGraph = graph ?: synchronized(this) {
            graph ?: TsuyuGraph(context.applicationContext).also { graph = it }
        }
    }
}
