/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.graphics.Bitmap
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.ConsentChoice
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessPresentationTest {
    @Test fun eachAnswerToARequestSendsTheChoiceItNames() {
        val answers = listOf(RequestStep.INITIAL, RequestStep.DURATION).flatMap { step ->
            AccessPresentation.from(AccessUi(loading = false, permission = true, step = step)).controls
        }.filter { it.action == AccessAction.CONFIRM }
        assertEquals(mapOf(
            R.string.access_deny to ConsentChoice.REFUSE,
            R.string.access_until_disconnect to ConsentChoice.CONNECTION,
            R.string.access_until_stop to ConsentChoice.UNTIL_STOP,
            R.string.access_permanent to ConsentChoice.PERMANENT,
        ), answers.associate { it.label to it.choice })
    }

    @Test fun eachGroupNamesItsMembersAndOffersTheActionOfItsState() {
        val icon = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val rows = listOf(
            AccessRow(10001, listOf(AccessApp("First", icon), AccessApp("Member", icon))),
            AccessRow(10002, listOf(AccessApp("Pending", icon)), cleanupPending = true),
            AccessRow(10003, listOf(AccessApp("Refused", icon)), refused = true),
        )
        val controls = AccessPresentation.from(AccessUi(loading = false, rows = rows)).controls.filter { it.row != null }
        assertEquals(rows, controls.map { it.row })
        assertEquals(listOf(
            Triple("First, Member", AccessAction.REVOKE, R.string.access_revoke),
            Triple("Pending", AccessAction.REVOKE, R.string.access_finish_revoke),
            Triple("Refused", AccessAction.RESET, R.string.access_reset),
        ), controls.map { Triple(it.name, it.action, it.label) })
    }
}
