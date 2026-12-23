/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.persistence.StoredPersistence

val StoredPersistence.authorizedBefore: Boolean
    get() = enabled || keyRefresh == KeyRefreshOutcome.CURRENT ||
        record.outcome == RestartOutcome.RUNNING || record.outcome == RestartOutcome.RECOVERED
