/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ipc

enum class ConsentChoice(val wire: Int) {
    DISMISS(0),
    REFUSE(1),
    CONNECTION(2),
    UNTIL_STOP(3),
    PERMANENT(4);

    val grantsAccess get() = this == CONNECTION || this == UNTIL_STOP || this == PERMANENT

    companion object {
        fun fromWire(value: Int): ConsentChoice = requireNotNull(entries.find { it.wire == value })
    }
}

enum class ConsentOutcome(val wire: Int) {
    ACCEPTED(0),
    EXPIRED(1),
    OWNER_UNVERIFIED(2),
    FAILED(3);

    companion object {
        fun fromWire(value: Int): ConsentOutcome = requireNotNull(entries.find { it.wire == value })
    }
}

data class ConsentEnd(val token: String, val outcome: ConsentOutcome)
