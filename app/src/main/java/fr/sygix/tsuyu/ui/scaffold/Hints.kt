/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.Hint
import fr.sygix.tsuyu.ui.theme.HintKey

data class Hints(val center: String? = null, val back: String? = null, val browse: Boolean = true, val horizontal: Boolean = false)

@Composable
internal fun railHints() = listOf(
    Hint(HintKey.Vertical, stringResource(R.string.hint_change_section)),
    Hint(HintKey.Center, stringResource(R.string.hint_open)),
    Hint(HintKey.Back, stringResource(R.string.hint_close_menu)),
)

@Composable
internal fun contentHints(hints: Hints, chrome: Chrome, canBrowse: Boolean, back: String?) = listOfNotNull(
    if (chrome == Chrome.Full) Hint(HintKey.Left, stringResource(R.string.hint_menu)) else null,
    if (hints.browse && canBrowse) {
        Hint(if (hints.horizontal) HintKey.Horizontal else HintKey.Vertical, stringResource(R.string.hint_browse))
    } else null,
    hints.center?.let { Hint(HintKey.Center, it) },
    back?.let { Hint(HintKey.Back, it) },
)
