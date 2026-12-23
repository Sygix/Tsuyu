/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import fr.sygix.tsuyu.R

enum class AccessAction { RETRY, BACK, REVOKE, RESET }

data class AccessControl(
    val id: String,
    val action: AccessAction,
    val label: Int,
    val row: AccessRow? = null,
    val name: String = "",
    val up: String? = null,
    val down: String? = null,
)

data class AccessPresentation(val title: Int, val body: Int, val controls: List<AccessControl>, val focus: String) {
    companion object {
        fun id(row: AccessRow) = if (row.refused) "reset-${row.uid}" else "revoke-${row.uid}"
        fun from(ui: AccessUi): AccessPresentation {
            val controls = when {
                ui.loading || ui.error -> listOf(
                    AccessControl("access-back", AccessAction.BACK, R.string.return_home),
                    AccessControl("access-retry", AccessAction.RETRY, R.string.retry),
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
                control.copy(up = controls.getOrNull(index - 1)?.id, down = controls.getOrNull(index + 1)?.id)
            }
            val preferred = if (ui.returnFocused) "access-back" else ui.rows.firstOrNull { it.uid == ui.focus }?.let(::id)
            val focus = preferred?.takeIf { id -> controls.any { it.id == id } } ?: controls.first().id
            return AccessPresentation(
                R.string.access_apps,
                when {
                    ui.resetFailed != null -> R.string.access_reset_error
                    ui.error && ui.retryRevoke != null -> R.string.access_cleanup_error
                    ui.error -> R.string.access_error
                    ui.loading -> R.string.checking_body
                    ui.rows.isEmpty() -> if (ui.unverifiedConnections.isEmpty()) R.string.access_empty else R.string.access_no_active_decisions
                    else -> R.string.access_list_effect
                },
                navigation,
                focus,
            )
        }
    }
}
