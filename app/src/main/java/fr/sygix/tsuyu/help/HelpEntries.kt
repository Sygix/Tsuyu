/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.HelpOverview
import fr.sygix.tsuyu.host.ProblemPage
import fr.sygix.tsuyu.host.Troubleshooting
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.ui.scaffold.Section

fun EntryProviderScope<Destination>.helpEntries(host: TsuyuHost) {
    entry<HelpOverview> { HelpScreen(host.frame(HelpOverview)) { host.open(Troubleshooting) } }
    entry<Troubleshooting> { TroubleshootingScreen(host.frame(Troubleshooting)) { host.open(ProblemPage(it)) } }
    entry<ProblemPage> { page ->
        val settings = TsuyuGraph.get(LocalContext.current).settings
        ProblemScreen(host.frame(page), page.problem) { link, failed ->
            when (link) {
                HelpLink.SETTINGS -> host.openSettings(settings.read().first, failed)
                HelpLink.HOME -> host.section(Section.HOME)
                HelpLink.APPLICATIONS -> host.open(ApplicationsList)
            }
        }
    }
}
