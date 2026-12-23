/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.language

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.LoadingVisual
import fr.sygix.tsuyu.ui.theme.NoticePanel
import fr.sygix.tsuyu.ui.theme.SettingRow
import fr.sygix.tsuyu.ui.theme.Severity
import fr.sygix.tsuyu.ui.theme.SettingRows
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuType

private val retryKey = FocusKey("language-retry")
private fun key(language: AppLanguage?) = FocusKey("language-${language?.tag ?: "system"}")

@Composable
fun LanguageScreen(ui: LanguageUi, frame: ScreenFrame, onSelect: (AppLanguage?) -> Unit, onRetry: () -> Unit) {
    val confirmed = ui.language.takeUnless { ui.uncertain }
    val focus = rememberScreenFocus(frame, if (confirmed != null) key(confirmed.selected) else retryKey.takeIf { ui.error })
    TsuyuScaffold(
        frame, focus, stringResource(R.string.language_title), Hints(stringResource(R.string.hint_choose)),
        subtitle = stringResource(R.string.language_body),
    ) {
        if (ui.error) {
            NoticePanel(stringResource(if (ui.uncertain) R.string.language_uncertain else R.string.language_error), Severity.Failure)
            ActionButton(
                stringResource(R.string.settings_retry), onRetry, Modifier.focusKey(focus, retryKey).testTag("language-retry"), icon = R.drawable.ic_refresh,
            )
        }
        if (ui.language == null && ui.loading) LoadingVisual()
        SettingRows {
            (listOf(null) + AppLanguage.entries).forEach { language ->
                val chosen = confirmed != null && confirmed.selected == language
                SettingRow(
                    language?.nativeName ?: stringResource(R.string.language_system),
                    ui.language?.system?.nativeName.takeIf { language == null },
                    Modifier.focusKey(focus, key(language), confirmed != null).testTag(key(language).id).semantics { selected = chosen },
                    if (confirmed != null) ({ onSelect(language) }) else null,
                    if (chosen) R.drawable.ic_radio_button_checked else R.drawable.ic_radio_button_unchecked,
                    if (chosen) TsuyuColors.mint else TsuyuColors.muted,
                )
            }
        }
        if (ui.language != null && ui.language.system == null) {
            Text(
                stringResource(R.string.language_system_unsupported, AppLanguage.fallback.nativeName),
                Modifier.testTag("language-system-detail"), Tone.Sun.onContainer, style = TsuyuType.bodyM,
            )
        }
    }
}
