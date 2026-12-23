/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.applications.ClientFeed
import fr.sygix.tsuyu.applications.ClientGroup
import fr.sygix.tsuyu.applications.ClientsState
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.language.AppLanguage
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServerAccess
import fr.sygix.tsuyu.start.ServerLauncher
import fr.sygix.tsuyu.start.ServerShutdown
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.start.SystemSettings
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.robolectric.Shadows.shadowOf

internal val runningHome = HomeState(
    start = StartState(Phase.RUNNING), serverAlive = true, saved = StoredPersistence(enabled = true),
    persistence = PersistenceUi(enabled = true, uid = Preparation.READY, pkg = Preparation.READY, loading = false, enabledKnown = true),
    clients = ClientsState.Ready(listOf(
        ClientGroup(1, "sygixos", listOf("SygixOs"), DiagnosticConsent.ALLOWED),
        ClientGroup(2, "dev.flicky", listOf("Flicky"), DiagnosticConsent.CONNECTION),
        ClientGroup(3, "app.lounge", listOf("Lounge"), DiagnosticConsent.UNTIL_STOP),
    )),
    updates = HomeUpdates(), language = AppLanguage.FRENCH, catalogCount = 8,
)

internal fun asTelevision() =
    shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)

@Composable
internal fun LargeText(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f), content)

internal class HomeFixture(scope: CoroutineScope) {
    var debugging = Debugging.ENABLED
    var launches = 0
    var recovered = 0
    var recover: suspend () -> Unit = {}
    var reads = 0
    var stopped = 0
    var answered = true
    val answer = CompletableDeferred<Unit>()
    val clearedLosses = mutableListOf<Set<LostSetting>>()
    var clearedUpdates = 0
    val updates = MutableStateFlow<HomeUpdates?>(null)
    val lost = MutableStateFlow(emptySet<LostSetting>())
    val storage = FakePersistenceStorage().apply { value = StoredPersistence(enabled = true) }
    val server = MutableStateFlow<ITsuyuServer?>(null)
    val live = TestServerStub()
    val coordinator = StartCoordinator(
        object : SystemSettings { override fun read() = (debugging == Debugging.ENABLED) to debugging },
        object : ServerAccess { override suspend fun alive() = server.value != null },
        object : ServerLauncher {
            override suspend fun launch(progress: (Phase) -> Unit) {
                launches++
                progress(Phase.AUTHORIZING)
                if (!answered) answer.await()
                server.value = live
            }
        }, direct,
    )
    val manual = ManualService(coordinator, ActivationPolicy(storage), server, ServerShutdown(direct) { server.value },
        scope, direct, onPause = { stopped++ }, onResume = {}, report = {}, recovered = { recovered++; recover() })
    val feed = ClientFeed(MutableStateFlow<ClientsState>(ClientsState.Loading), server, emptyFlow(),
        { reads++; listOf(ClientGroup(1, "app", listOf("App"), DiagnosticConsent.ALLOWED)) }, direct)
    fun home(saved: suspend () -> StoredPersistence = storage::read) = home(flow { emit(saved()) })
    fun home(saved: Flow<StoredPersistence>) = HomeViewModel(coordinator, manual, feed, HomeSources(
        compatible = flowOf(true), persistence = flowOf(PersistenceUi(loading = false, enabledKnown = true)), saved = saved,
        lost = lost, catalogCount = flowOf(null), updates = updates,
        clearLost = clearedLosses::add, clearUpdated = { clearedUpdates++ },
    ))
}
