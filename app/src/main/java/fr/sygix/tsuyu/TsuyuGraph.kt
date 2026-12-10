/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Context
import android.util.Log
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.KeyRefreshWorker
import fr.sygix.tsuyu.start.*
import kotlinx.coroutines.launch

class TsuyuGraph private constructor(private val context: Context) {
    val consent = fr.sygix.tsuyu.access.ConsentStorage(context)
    val persistence = fr.sygix.tsuyu.persistence.PersistenceStore(context)
    val activation = ActivationPolicy(persistence) { Log.e("Tsuyu", "Automatic activation policy unavailable", it) }
    val requestEnded = kotlinx.coroutines.flow.MutableSharedFlow<fr.sygix.tsuyu.ipc.ConsentEnd>(extraBufferCapacity = 16)
    val accessRevision = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val compatibility = kotlinx.coroutines.flow.MutableStateFlow(true)
    val broker = ServerBroker(context)
    val settings = AndroidSettings(context)
    private val io = BoundedIo()
    val coordinator = StartCoordinator(settings, ServerReadiness(io) {
        val server = broker.server.value
        try {
            when {
                server == null || !server.asBinder().isBinderAlive -> ServerStatus.ABSENT
                server.uid != 2000 -> throw StartException(Failure.LAUNCH)
                server.isReady -> ServerStatus.READY
                else -> ServerStatus.PENDING
            }
        } catch (gone: android.os.DeadObjectException) {
            android.util.Log.w("Tsuyu", "Server died during status check", gone)
            ServerStatus.ABSENT
        }
    }, AuthorizationRecordingLauncher(LocalAdbLauncher(context, broker, io)) {
        persistence.keyRefreshed(fr.sygix.tsuyu.persistence.KeyRefreshOutcome.CURRENT)
    }, io) { failure -> android.util.Log.e("Tsuyu", "Startup operation failed", failure) }
    private val shutdown = ServerShutdown(io) { broker.server.value }
    suspend fun stopReplacedServer() = shutdown.stop()
    private suspend fun scheduleKeyRefresh() = activation.scheduleIfEnabled { KeyRefreshWorker.schedule(context, it) }
    val persistenceController = fr.sygix.tsuyu.persistence.PersistenceController(persistence, coordinator, { broker.server.value }, io,
        scheduleKeyRefresh = ::scheduleKeyRefresh,
        renewKey = { awaiting -> LocalAdbClient(context, io).renewKey(awaiting) },
        cancelKeyRefresh = { fr.sygix.tsuyu.persistence.KeyRefreshWorker.cancel(context) },
        activation = activation,
        currentEvent = { event ->
            fr.sygix.tsuyu.persistence.RestartEvents.current(event,
                android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT),
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime)
        },
    )
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default +
        kotlinx.coroutines.CoroutineExceptionHandler { _, failure -> android.util.Log.e("Tsuyu", "Background operation failed", failure) })
    val manualService = ManualService(coordinator, activation, broker.server, shutdown, scope, io,
        onPause = { KeyRefreshWorker.cancel(context) },
        onResume = ::scheduleKeyRefresh,
        report = { Log.e("Tsuyu", "Manual service operation failed", it) },
        settleUpdateBeforePause = { distribution.settleUpdateBeforePause(it) },
    )
    init {
        scope.launch {
            try {
                scheduleKeyRefresh()
            } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                android.util.Log.e("Tsuyu", "ADB key refresh scheduling timed out", timeout)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (failure: Exception) { android.util.Log.e("Tsuyu", "ADB key refresh scheduling failed", failure) }
        }
    }
    val distribution: fr.sygix.tsuyu.distribution.Distribution = fr.sygix.tsuyu.distribution.createDistribution(context, this)
    companion object {
        @Volatile private var graph: TsuyuGraph? = null
        fun get(context: Context): TsuyuGraph = graph ?: synchronized(this) {
            graph ?: TsuyuGraph(context.applicationContext).also { graph = it }
        }
    }
}
