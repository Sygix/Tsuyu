/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import moe.shizuku.server.IShizukuApplication
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientDiagnosticsTest {
    private val first = ClientInstallation("first.client", 10001, 1, 1, 1)
    private val shared = ClientInstallation("shared.client", first.uid, 1, 1, 1)
    private val delivery = DiagnosticDeliveryEvidence {}

    @Test
    @Config(sdk = [28, 29])
    fun registeringTheSameBinderTwiceLeavesNoDeathRecipientAfterOneUnregister() {
        val changes = DiagnosticsChanges()
        val recipients = mutableSetOf<IBinder.DeathRecipient>()
        var notifications = 0
        val observer = object : ITsuyuDiagnosticsObserver.Stub() {
            override fun changed() { notifications++ }
            override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) { recipients.add(recipient) }
            override fun unlinkToDeath(recipient: IBinder.DeathRecipient, flags: Int) = recipients.remove(recipient)
        }
        val retry = object : ITsuyuDiagnosticsObserver by observer {}

        changes.watch(observer, true)
        changes.watch(retry, true)
        changes.changed()
        assertEquals(1, notifications)
        changes.watch(retry, false)
        changes.changed()
        assertEquals(1, notifications)
        assertTrue("A death recipient still holds the unregistered observer", recipients.isEmpty())
    }

    @Test fun providerReturnDoesNotImplyAttachmentOrConsent() = Deadline().use { deadline ->
        val group = installedGroup(first)
        val diagnostics = ClientDiagnostics(deadline, { listOf(first) }, { first }, { group },
            { DiagnosticConsent.UNDECIDED }, { emptyList() }, delivery, { true })
        val detected = diagnostics.snapshot().single()
        assertEquals(DiagnosticDelivery.UNKNOWN, detected.delivery)
        assertEquals(DiagnosticAttachment.UNCONFIRMED, detected.attachment)
        assertEquals(DiagnosticConsent.UNDECIDED, detected.consent)

        delivery.finish(delivery.start(first), DiagnosticDelivery.OBSERVED)
        val delivered = diagnostics.snapshot().single()
        assertEquals(detected.copy(delivery = DiagnosticDelivery.OBSERVED), delivered)

        delivery.finish(delivery.start(first), DiagnosticDelivery.PROVIDER_UNAVAILABLE)
        assertEquals(DiagnosticDelivery.PROVIDER_UNAVAILABLE, diagnostics.snapshot().single().delivery)
        delivery.finish(delivery.start(first), DiagnosticDelivery.FAILED)
        assertEquals(DiagnosticDelivery.FAILED, diagnostics.snapshot().single().delivery)
    }

    @Test fun sharedGroupNeverAttributesConnectionFromSelfReportedPackage() = Deadline().use { deadline ->
        var group = installedGroup(first, shared)
        var live = listOf(attachment(group, first.name))
        val diagnostics = ClientDiagnostics(deadline, { group.installations.values.toList() },
            { group.installations[it] }, { group }, { DiagnosticConsent.REFUSED }, { live }, delivery, { true })
        val results = diagnostics.snapshot()
        assertEquals(setOf(first.name, shared.name), results.map { it.packageName }.toSet())
        assertTrue(results.all { it.attachment == DiagnosticAttachment.GROUP && it.consent == DiagnosticConsent.REFUSED })

        group = installedGroup(first)
        assertEquals(DiagnosticAttachment.UNCONFIRMED, diagnostics.snapshot().single().attachment)
        live = listOf(attachment(group, first.name))
        assertEquals(DiagnosticAttachment.APP, diagnostics.snapshot().single().attachment)

        group = installedGroup(first.copy(updated = 2))
        assertEquals(DiagnosticAttachment.UNCONFIRMED, diagnostics.snapshot().single().attachment)
    }

    @Test fun staleOrUnverifiedConsentIsReadOnlyAndUninstalledClientIsDropped() = Deadline().use { deadline ->
        val previous = installedGroup(first).access.copy(members = mapOf(first.name to "previous-signer"))
        var writes = 0
        val saved = listOf(AccessDecision(previous, false))
        val access = AccessAuthority({ error("Mutating decision path") }, object : AccessStorage {
            override fun read(): List<AccessDecision> = saved
            override fun write(decisions: List<AccessDecision>) { writes++ }
        })
        var group: InstalledClientGroup? = installedGroup(first)
        var current: ClientInstallation? = first
        val diagnostics = ClientDiagnostics(deadline, { listOf(first) }, { current }, { requireNotNull(group) },
            { if (access.inspectDecision(it) == null) DiagnosticConsent.UNDECIDED else DiagnosticConsent.REFUSED },
            { emptyList() }, delivery, { true })
        assertEquals(DiagnosticConsent.UNDECIDED, diagnostics.snapshot().single().consent)
        group = null
        assertEquals(DiagnosticConsent.UNVERIFIED, diagnostics.snapshot().single().consent)
        current = null
        assertTrue(diagnostics.snapshot().isEmpty())
        assertEquals(0, writes)
    }

    @Test fun missingPackageWatchRejectsEvidenceAndRetryEnumeratesAgainAfterUninstallWithoutWritingConsent() = Deadline().use { deadline ->
        val group = installedGroup(first)
        val stored = listOf(AccessDecision(group.access, true))
        var writes = 0
        val access = AccessAuthority({ group.access }, object : AccessStorage {
            override fun read(): List<AccessDecision> = stored
            override fun write(decisions: List<AccessDecision>) { writes++ }
        })
        val identity = ClientIdentity(deadline) { group.access }
        var firmwareAllowsWatch = false
        var attempts = 0
        val observePackages = identity.packageObservation(0, {}) { _, _, _ ->
            attempts++
            check(firmwareAllowsWatch) { "Package observer unavailable" }
        }
        var installed = listOf(first)
        var enumerations = 0
        val diagnostics = ClientDiagnostics(deadline, { enumerations++; installed }, { first }, { group },
            { if (access.inspectDecision(it)?.allowed == true) DiagnosticConsent.ALLOWED else DiagnosticConsent.UNDECIDED },
            { listOf(attachment(group, first.name)) }, delivery, observePackages)
        assertFalse(observePackages())
        assertThrows(IllegalStateException::class.java) { diagnostics.snapshot() }
        assertEquals(0, enumerations)

        installed = emptyList()
        assertThrows(IllegalStateException::class.java) { diagnostics.snapshot() }
        assertEquals(0, enumerations)
        firmwareAllowsWatch = true
        assertTrue(diagnostics.snapshot().isEmpty())
        assertTrue(diagnostics.snapshot().isEmpty())
        assertEquals(4, attempts)
        assertEquals(2, enumerations)
        assertEquals(0, writes)
    }

    @Test fun lateDeliveryCannotOverwriteASupersedingAttemptOrMigrateToReplacement() {
        val late = delivery.start(first)
        delivery.finish(late, DiagnosticDelivery.FAILED, completed = false)
        val newer = delivery.start(first)
        delivery.finish(newer, DiagnosticDelivery.PROVIDER_UNAVAILABLE)
        delivery.finish(late, DiagnosticDelivery.OBSERVED)
        assertEquals(DiagnosticDelivery.PROVIDER_UNAVAILABLE, delivery.outcome(first))
        val replacement = first.copy(installed = 2)
        assertEquals(DiagnosticDelivery.UNKNOWN, delivery.outcome(replacement))
        val removed = delivery.start(first)
        delivery.forget(first.name)
        delivery.finish(removed, DiagnosticDelivery.OBSERVED)
        assertEquals(DiagnosticDelivery.UNKNOWN, delivery.outcome(first))
    }

    @Test fun blockedEnumerationFailsTheWholeSnapshotInsteadOfReportingNoApps() = Deadline { 100 }.use { deadline ->
        val blocked = CountDownLatch(1)
        val diagnostics = ClientDiagnostics(deadline, { blocked.await(); emptyList() }, { null },
            { error("No group") }, { DiagnosticConsent.UNVERIFIED }, { emptyList() }, delivery, { true })
        try {
            val failure = assertThrows(IllegalStateException::class.java) { diagnostics.snapshot() }
            assertTrue(failure.cause is TimeoutException)
        } finally { blocked.countDown() }
    }

    @Test fun snapshotPagesAreBoundedCompleteAndManagerOnly() {
        val rows = (1..200).map {
            ClientDiagnostic("client.package$it", "key$it", DiagnosticDelivery.UNKNOWN,
                DiagnosticAttachment.UNCONFIRMED, DiagnosticConsent.UNDECIDED)
        }
        var caller = 10002
        val snapshot = DiagnosticsSnapshot(10002, rows) { caller }
        val received = mutableListOf<ClientDiagnostic>()
        while (received.size < rows.size) {
            val page = snapshot.getPage(received.size)
            assertEquals(rows.size, page.getInt("total"))
            val parcel = Parcel.obtain()
            try {
                parcel.writeBundle(page)
                assertTrue(parcel.dataSize() < 64 * 1024)
            } finally { parcel.recycle() }
            repeat(page.size() - 1) { received += ClientDiagnostic.from(requireNotNull(page.getBundle(it.toString()))) }
        }
        assertEquals(rows, received)
        caller++
        assertThrows(SecurityException::class.java) { snapshot.getPage(0) }
    }

    private fun installedGroup(vararg apps: ClientInstallation): InstalledClientGroup = InstalledClientGroup(
        AccessGroup(first.uid, apps.associate { it.name to "signer" }), apps.associateBy { it.name },
    )

    private fun attachment(group: InstalledClientGroup, name: String) =
        ClientRecord(first.uid, 200, group, 13, object : IShizukuApplication.Stub() {
            override fun bindApplication(data: Bundle) = Unit
            override fun dispatchRequestPermissionResult(code: Int, data: Bundle) = Unit
            override fun showPermissionConfirmation(uid: Int, pid: Int, name: String, code: Int) = Unit
        }, name)
}
