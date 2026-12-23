/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.distribution

import androidx.annotation.StringRes
import fr.sygix.tsuyu.ui.theme.AppState

data class UpdateSummary(@param:StringRes val text: Int, val argument: String? = null, val state: AppState = AppState.Working)
