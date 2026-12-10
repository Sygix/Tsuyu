/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.ConsentChoice

enum class AccessAction { CONFIRM, CHOOSE_DURATION, RETRY, BACK, REVOKE, RESET }

data class AccessControl(
    val id: String,
    val action: AccessAction,
    val label: Int,
    val row: AccessRow? = null,
    val name: String = "",
    val up: String? = null,
    val down: String? = null,
    val left: String? = null,
    val right: String? = null,
    val choice: ConsentChoice? = null,
)

data class AccessPresentation(val title: Int, val body: Int, val controls: List<AccessControl>, val focus: String) {
    companion object {
        fun id(row: AccessRow) = if (row.refused) "reset-${row.uid}" else "revoke-${row.uid}"
        fun from(ui: AccessUi): AccessPresentation {
            val controls = when {
                ui.permission && ui.error -> listOf(AccessControl("access-close", AccessAction.BACK, R.string.access_close))
                ui.permission && ui.loading -> listOf(AccessControl("access-close", AccessAction.BACK, R.string.access_close))
                ui.loading || ui.error -> listOf(
                    AccessControl("access-back", AccessAction.BACK, R.string.return_home),
                    AccessControl("access-retry", AccessAction.RETRY, R.string.retry),
                )
                ui.permission && ui.step == RequestStep.DURATION -> listOf(
                    AccessControl("access-connection", AccessAction.CONFIRM, R.string.access_until_disconnect, choice = ConsentChoice.CONNECTION),
                    AccessControl("access-until-stop", AccessAction.CONFIRM, R.string.access_until_stop, choice = ConsentChoice.UNTIL_STOP),
                    AccessControl("access-permanent", AccessAction.CONFIRM, R.string.access_permanent, choice = ConsentChoice.PERMANENT),
                )
                ui.permission -> listOf(
                    AccessControl("access-deny", AccessAction.CONFIRM, R.string.access_deny, choice = ConsentChoice.REFUSE),
                    AccessControl("access-choose-duration", AccessAction.CHOOSE_DURATION, R.string.access_choose_duration),
                )
                else -> ui.rows.map { row ->
                    val names = row.apps.joinToString { it.name }
                    when {
                        row.refused -> AccessControl(id(row), AccessAction.RESET, R.string.access_reset, row, names)
                        row.cleanupPending -> AccessControl(id(row), AccessAction.REVOKE, R.string.access_finish_revoke, row, names)
                        else -> AccessControl(id(row), AccessAction.REVOKE, R.string.access_revoke, row, names)
                    }
                } + AccessControl("access-back", AccessAction.BACK, R.string.return_home)
            }
            val navigation = controls.mapIndexed { index, control ->
                val previous = controls.getOrNull(index - 1)?.id
                val next = controls.getOrNull(index + 1)?.id
                if (ui.permission && ui.step != RequestStep.DURATION) control.copy(left = previous, right = next)
                else control.copy(up = previous, down = next)
            }
            val preferred = when {
                ui.permission && ui.step == RequestStep.RETURNED -> "access-choose-duration"
                !ui.permission && ui.returnFocused -> "access-back"
                !ui.permission -> ui.rows.firstOrNull { it.uid == ui.focus }?.let(::id)
                else -> null
            }
            val focus = preferred?.takeIf { id -> controls.any { it.id == id } } ?: controls.first().id
            return AccessPresentation(
                when {
                    !ui.permission -> R.string.access_apps
                    ui.requestFailure == RequestFailure.EXPIRED -> R.string.access_expired_title
                    ui.requestFailure == RequestFailure.CONNECTION_UNAVAILABLE -> R.string.access_connection_unavailable_title
                    !ui.error && ui.step == RequestStep.DURATION -> R.string.access_duration_title
                    else -> R.string.access_request
                },
                when {
                    ui.resetFailed != null -> R.string.access_reset_error
                    ui.requestFailure == RequestFailure.EXPIRED -> R.string.access_expired_body
                    ui.requestFailure == RequestFailure.CONNECTION_UNAVAILABLE -> R.string.access_connection_unavailable_body
                    ui.requestFailure == RequestFailure.OWNER_UNVERIFIED -> R.string.access_request_unverified
                    ui.requestFailure == RequestFailure.UNAVAILABLE -> R.string.access_request_unavailable
                    ui.error && ui.retryRevoke != null -> R.string.access_cleanup_error
                    ui.error -> R.string.access_error
                    ui.loading -> R.string.checking_body
                    ui.permission && ui.step == RequestStep.DURATION -> R.string.access_duration_body
                    ui.permission -> R.string.access_effect
                    ui.rows.isEmpty() -> if (ui.unverifiedConnections.isEmpty()) R.string.access_empty else R.string.access_no_active_decisions
                    else -> R.string.access_list_effect
                },
                navigation,
                focus,
            )
        }
    }
}
