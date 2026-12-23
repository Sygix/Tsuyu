/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.clients

import android.os.Bundle
import fr.sygix.tsuyu.applications.ApplicationsFilter
import fr.sygix.tsuyu.applications.ApplicationsPresenter
import fr.sygix.tsuyu.applications.ApplicationsUi
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientSnapshotReaderTest {
    private fun read(server: ClientsServer) = ClientSnapshotReader(server.apps::get).read(server)

    @Test fun decisionsComeFromTheCurrentAccessList() {
        val server = ClientsServer("permanent", "connection", "until-stop", "refused", "pending", "undecided")
        server.decide("permanent", ConsentChoice.PERMANENT)
        server.decide("connection", ConsentChoice.CONNECTION)
        server.decide("until-stop", ConsentChoice.UNTIL_STOP)
        server.decide("refused", ConsentChoice.REFUSE)
        server.decide("pending", null)
        assertEquals(mapOf(
            "permanent" to DiagnosticConsent.ALLOWED, "connection" to DiagnosticConsent.CONNECTION,
            "until-stop" to DiagnosticConsent.UNTIL_STOP, "refused" to DiagnosticConsent.REFUSED,
            "pending" to DiagnosticConsent.REVOCATION_PENDING, "undecided" to DiagnosticConsent.UNDECIDED,
        ), read(server).associate { it.names.single() to it.consent })
    }

    @Test fun anAppReinstalledWithAnotherKeyIsUndecided() {
        val server = ClientsServer("app")
        server.decide("app", ConsentChoice.PERMANENT)
        assertEquals(DiagnosticConsent.ALLOWED, read(server).single().consent)
        val former = server.uid("app")
        server.apps["app"] = InstalledApp(former + 1, "app")
        val group = read(server).single()
        assertEquals(former, server.decisions.single().uid)
        assertEquals(former + 1, group.uid)
        assertEquals(DiagnosticConsent.UNDECIDED, group.consent)
        assertEquals("", group.actionToken)
        assertEquals(ApplicationsFilter.OTHER, (ApplicationsPresenter.list(ClientsState.Ready(listOf(group))) as ApplicationsUi.Content).filter)
    }

    @Test fun appsOfOneUidFormOneGroupWithEveryMember() {
        val server = ClientsServer("flicky", "fluffy", "hidden-member")
        listOf("flicky", "fluffy", "hidden-member").forEach { server.apps[it] = InstalledApp(7, it) }
        server.evidence["flicky"] = ClientsServer.diagnostic("flicky", DiagnosticDelivery.OBSERVED, DiagnosticAttachment.GROUP)
        server.decide("flicky", ConsentChoice.PERMANENT)
        val group = read(server).single()
        assertEquals(listOf("flicky", "fluffy", "hidden-member"), group.names)
        assertEquals(DiagnosticAttachment.GROUP, group.attachment)
        assertEquals(DiagnosticDelivery.OBSERVED, group.delivery)
        assertEquals("token-7", group.actionToken)
    }

    @Test fun anUninstalledAppIsLeftOutEvenWithARecordedDecision() {
        val server = ClientsServer("gone", "here")
        server.decide("gone", null)
        server.apps.remove("gone")
        assertEquals(listOf("here"), read(server).flatMap { it.names })
    }

    @Test fun reportedFailuresAndLostConnectionsReachTheirGroupOnly() {
        val server = ClientsServer("failed", "lost", "fine")
        server.undelivered += "failed"
        server.lost += "lost"
        val groups = read(server).associateBy { it.names.single() }
        assertEquals(setOf("failed"), groups.filterValues { it.delivery == DiagnosticDelivery.FAILED }.keys)
        assertEquals(setOf("lost"), groups.filterValues { it.connectionLost }.keys)
    }

    @Test(expected = IllegalStateException::class) fun aTruncatedSnapshotIsAnError() {
        val server = object : fr.sygix.tsuyu.start.TestServerStub() {
            override fun getClientDiagnostics() = object : fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot.Stub() {
                override fun getPage(offset: Int) = Bundle().apply { putInt("total", 2) }
            }
        }
        ClientSnapshotReader { null }.read(server)
    }
}
