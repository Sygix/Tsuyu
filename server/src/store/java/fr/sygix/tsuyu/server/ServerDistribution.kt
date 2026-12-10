/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

internal fun updateInstallation(context: android.content.Context, userId: Int, managerUid: Int): UpdateInstallation =
    UpdateInstallation { _, _, _, _, _ -> InstallOutcome(InstallStatus.UNSUPPORTED) }
