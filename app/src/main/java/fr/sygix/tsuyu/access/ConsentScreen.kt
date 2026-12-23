/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ui.scaffold.Chrome
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFocus
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.ActionGrid
import fr.sygix.tsuyu.ui.theme.ActionTile
import fr.sygix.tsuyu.ui.theme.ActionWidth
import fr.sygix.tsuyu.ui.theme.IllustratedPage
import fr.sygix.tsuyu.ui.theme.LargeBadge
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuGradients
import fr.sygix.tsuyu.ui.theme.TsuyuShapes
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType

private const val LARGE_TEXT = 1.1f
private val Close = FocusKey("close")
private val ConsentTile.key get() = FocusKey(name)

@Composable
fun ConsentScreen(
    ui: ConsentUi,
    choose: (ConsentChoice) -> Unit,
    close: () -> Unit,
    request: String = "",
    now: () -> Long = SystemClock::uptimeMillis,
) = key(request) {
    BackHandler(onBack = close)
    val frame = remember(close) { ScreenFrame(Section.APPLICATIONS, onBack = close) }
    val focus = rememberScreenFocus(frame, when (ui) {
        is ConsentUi.Asking -> ConsentTile.entries.first().key
        is ConsentUi.Failed -> Close
        ConsentUi.Loading, ConsentUi.Finished -> null
    })
    val center = stringResource(R.string.hint_choose)
    val hints = when (ui) {
        is ConsentUi.Asking -> Hints(center, stringResource(R.string.consent_refuse), horizontal = true)
        is ConsentUi.Failed -> Hints(center, stringResource(R.string.consent_hint_back), browse = false)
        ConsentUi.Loading, ConsentUi.Finished -> Hints(back = stringResource(R.string.consent_refuse), browse = false)
    }
    TsuyuScaffold(frame, focus, title = null, hints, chrome = Chrome.Dimmed) {
        when (ui) {
            ConsentUi.Loading -> Text(stringResource(R.string.consent_loading), color = TsuyuColors.muted, style = TsuyuType.bodyL)
            is ConsentUi.Asking -> Question(ui.apps, focus, choose, now)
            is ConsentUi.Failed -> Failure(ui.failure, focus, close)
            ConsentUi.Finished -> Unit
        }
    }
}

@Composable
private fun Question(apps: List<AccessApp>, focus: ScreenFocus, choose: (ConsentChoice) -> Unit, now: () -> Long) {
    val gate = rememberPressGate(now)
    val tight = LocalDensity.current.fontScale > LARGE_TEXT
    IdentityCard(stringResource(R.string.consent_title), stringResource(R.string.consent_body), apps, tight)
    ActionGrid(ConsentTile.entries, Modifier.padding(top = if (tight) 0.dp else TsuyuSpacing.xl).pressesThrough(gate)) { tile, modifier ->
        val (icon, tone) = when (tile) {
            ConsentTile.ALWAYS -> R.drawable.ic_verified_user to Tone.Primary
            ConsentTile.UNTIL_DISCONNECT -> R.drawable.ic_schedule to Tone.Mint
            ConsentTile.UNTIL_STOP -> R.drawable.ic_timer to Tone.Lilac
            ConsentTile.REFUSE -> R.drawable.ic_block to Tone.Error
        }
        ActionTile(stringResource(tile.label), { if (gate.open) choose(tile.choice) }, icon, modifier.focusKey(focus, tile.key), stringResource(tile.effect), tone)
    }
}

@Composable
private fun Failure(failure: ConsentFailure, focus: ScreenFocus, close: () -> Unit) {
    IllustratedPage(TsuyuGradients.panel, {
        when (failure) {
            ConsentFailure.EXPIRED -> LargeBadge(R.drawable.ic_timer_off, Tone.Sun)
            ConsentFailure.CONNECTION_UNAVAILABLE -> LargeBadge(R.drawable.ic_link_off, Tone.Peach, TsuyuShapes.cookie6)
            ConsentFailure.OWNER_UNVERIFIED -> LargeBadge(R.drawable.ic_gpp_maybe, Tone.Peach, TsuyuShapes.cookie9)
            ConsentFailure.UNCONFIRMED -> LargeBadge(R.drawable.ic_help, Tone.Sun)
            ConsentFailure.UNAVAILABLE -> LargeBadge(R.drawable.ic_error, Tone.Error)
        }
    }) {
        Text(stringResource(failure.title), color = TsuyuColors.text, style = TsuyuType.display)
        Text(stringResource(failure.body), color = TsuyuColors.muted, style = TsuyuType.bodyL)
        Spacer(Modifier.height(TsuyuSpacing.xs))
        ActionButton(stringResource(R.string.consent_close), close, Modifier.width(ActionWidth).focusKey(focus, Close), icon = R.drawable.ic_close)
    }
}
