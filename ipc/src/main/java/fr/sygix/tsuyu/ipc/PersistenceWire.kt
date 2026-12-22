/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ipc

import android.os.Bundle

data class PersistenceWire(
    val uid: Preparation,
    val pkg: Preparation,
    val expiry: Long?,
    val ready: Boolean,
    val schedulable: Boolean,
) {
    fun toBundle() = Bundle().apply {
        putString("uid", uid.name)
        putString("package", pkg.name)
        if (expiry != null) putLong("expiry", expiry)
        putBoolean("ready", ready)
        putBoolean("schedulable", schedulable)
    }

    companion object {
        fun fromBundle(bundle: Bundle) = PersistenceWire(
            uid = Preparation.decode(bundle.getString("uid")),
            pkg = Preparation.decode(bundle.getString("package")),
            expiry = if (bundle.containsKey("expiry")) bundle.getLong("expiry") else null,
            ready = bundle.getBoolean("ready"),
            schedulable = bundle.getBoolean("schedulable"),
        )
    }
}
