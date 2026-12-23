/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Problem
import fr.sygix.tsuyu.ui.theme.Severity
import fr.sygix.tsuyu.ui.theme.severityOf
import org.junit.Assert.assertEquals
import org.junit.Test

internal class HelpPresenterTest {
    @Test fun eachProblemHasItsOwnPageSeverityAndSafeLink() {
        val expected = listOf(
            Row(Problem.SETTINGS_UNAVAILABLE, R.string.help_settings, Severity.Failure, HelpLink.SETTINGS),
            Row(Problem.DEBUGGING_MISSING, R.string.help_debugging, Severity.Failure, HelpLink.SETTINGS),
            Row(Problem.NOT_RECOGNIZED, R.string.help_recognition, Severity.Failure, HelpLink.HOME),
            Row(Problem.REFUSED, R.string.help_refused, Severity.Failure, HelpLink.HOME),
            Row(Problem.TIMEOUT, R.string.help_timeout, Severity.Failure, HelpLink.HOME),
            Row(Problem.BUSY, R.string.help_busy, Severity.Attention, HelpLink.HOME),
            Row(Problem.START_UNCONFIRMED, R.string.help_unconfirmed, Severity.Attention, HelpLink.HOME),
            Row(Problem.APP_NOT_CONNECTED, R.string.help_app, Severity.Failure, HelpLink.APPLICATIONS),
        )
        assertEquals(expected, Problem.entries.map { problem ->
            HelpPresenter.problem(problem).let { Row(problem, it.title, severityOf(it.state), it.link) }
        })
        val pages = Problem.entries.map(HelpPresenter::problem)
        assertEquals(pages.size, pages.map { it.body }.toSet().size)
        assertEquals(pages.size, pages.map { it.next }.toSet().size)
    }

    private data class Row(val problem: Problem, val title: Int, val severity: Severity, val link: HelpLink)
}
