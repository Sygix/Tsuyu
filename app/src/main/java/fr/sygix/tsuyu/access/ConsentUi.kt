/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.ConsentChoice

sealed interface ConsentUi {
    data object Loading : ConsentUi
    data class Asking(val apps: List<AccessApp>) : ConsentUi
    data class Failed(val failure: ConsentFailure) : ConsentUi
    data object Finished : ConsentUi
}

enum class ConsentTile(val choice: ConsentChoice, @param:StringRes val label: Int, @param:StringRes val effect: Int) {
    ALWAYS(ConsentChoice.PERMANENT, R.string.consent_always, R.string.consent_effect_permanent),
    UNTIL_DISCONNECT(ConsentChoice.CONNECTION, R.string.consent_until_disconnect, R.string.consent_effect_until_close),
    UNTIL_STOP(ConsentChoice.UNTIL_STOP, R.string.consent_until_stop, R.string.consent_effect_until_stop),
    REFUSE(ConsentChoice.REFUSE, R.string.consent_refuse, R.string.consent_effect_none),
}

enum class ConsentFailure(@param:StringRes val title: Int, @param:StringRes val body: Int) {
    EXPIRED(R.string.consent_expired_title, R.string.consent_ask_again_body),
    CONNECTION_UNAVAILABLE(R.string.consent_connection_title, R.string.consent_ask_again_body),
    OWNER_UNVERIFIED(R.string.consent_unverified_title, R.string.consent_unverified_body),
    UNAVAILABLE(R.string.consent_unavailable_title, R.string.consent_unavailable_body),
    UNCONFIRMED(R.string.consent_unconfirmed_title, R.string.consent_unconfirmed_body),
}
