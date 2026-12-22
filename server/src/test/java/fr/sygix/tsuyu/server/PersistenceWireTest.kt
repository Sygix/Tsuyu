/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Bundle
import fr.sygix.tsuyu.ipc.PersistenceWire
import fr.sygix.tsuyu.ipc.Preparation
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PersistenceWireTest {
    private val released = Bundle().apply {
        putString("uid", "READY")
        putString("package", "DENIED")
        putLong("expiry", 604800000L)
        putBoolean("ready", false)
        putBoolean("schedulable", true)
    }
    private val wire = PersistenceWire(Preparation.READY, Preparation.DENIED, 604800000L, ready = false, schedulable = true)

    @Suppress("DEPRECATION")
    private fun contents(bundle: Bundle) = bundle.keySet().associateWith { bundle.get(it) }

    @Test fun writesAndReadsTheReleasedFormat() {
        assertEquals(contents(released), contents(wire.toBundle()))
        assertEquals(wire, PersistenceWire.fromBundle(released))
        released.remove("expiry")
        assertEquals(contents(released), contents(wire.copy(expiry = null).toBundle()))
        assertEquals(wire.copy(expiry = null), PersistenceWire.fromBundle(released))
    }

    @Test fun preparationNamesMatchTheRelease() {
        assertEquals(listOf("UNKNOWN", "READY", "DENIED", "UNSUPPORTED", "FAILED", "TIMEOUT"), Preparation.entries.map { it.name })
    }

    @Test fun unknownAndMissingValuesReadAsTheReleaseReadThem() {
        released.putString("uid", "FROM_A_NEWER_SERVER")
        released.putLong("expiry", 0L)
        assertEquals(wire.copy(uid = Preparation.UNKNOWN, expiry = 0L), PersistenceWire.fromBundle(released))
        assertEquals(
            PersistenceWire(Preparation.UNKNOWN, Preparation.UNKNOWN, expiry = null, ready = false, schedulable = false),
            PersistenceWire.fromBundle(Bundle()),
        )
    }
}
