/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateFormatTest {
    private val stable = Release("v0.9.0", "0.9.0", 900099, false, "https://example.org/tsuyu-0.9.0-standalone.apk", 5_000_000, "a".repeat(64), "https://example.org/v0.9.0")
    private val preview = Release("v0.10.0-rc.1", "0.10.0-rc.1", 1_000_061, true, "https://example.org/tsuyu.apk?a=1&b=\"é\"", Releases.MAX_SIZE, "0".repeat(64), "https://example.org/v0.10.0-rc.1")
    private val full = UpdateSaved(
        auto = true,
        prereleases = true,
        checkedAt = 1_790_000_000_000,
        result = UpdateController.AVAILABLE,
        retryAt = 1_790_000_360_000,
        releases = listOf(stable, preview),
        pending = Pending(stable.code, stable.version, "/data/user/0/fr.sygix.tsuyu/cache/update/900099.apk", 1_790_000_000_001, 7),
        target = stable.code,
        targetVersion = stable.version,
        noticeShown = false,
        observed = 800099,
        session = StagedUpdate(42, stable.code, committing = true),
    )
    private val states = listOf(
        UpdateSaved(),
        full,
        full.copy(auto = false),
        full.copy(prereleases = false),
        full.copy(checkedAt = null),
        full.copy(result = null),
        full.copy(retryAt = 0),
        full.copy(releases = emptyList()),
        full.copy(releases = listOf(preview)),
        full.copy(pending = null),
        full.copy(target = null),
        full.copy(targetVersion = null),
        full.copy(noticeShown = true),
        full.copy(observed = null),
        full.copy(session = null),
        full.copy(session = StagedUpdate(42, stable.code)),
        full.copy(observed = null, session = null),
        UpdateSaved(checkedAt = 1),
        UpdateSaved(releases = listOf(stable)),
        UpdateSaved(pending = full.pending),
        UpdateSaved(target = 1),
        UpdateSaved(targetVersion = "0.9.0"),
        UpdateSaved(observed = 1),
        UpdateSaved(session = StagedUpdate(1, 1)),
    ) + (UpdateCause.entries.map { it.name } + UpdateController.UP_TO_DATE + UpdateController.AVAILABLE).map { UpdateSaved(result = it) }

    @Test fun stateWrittenByV080IsReadUnchanged() {
        assertTrue(UpdateStoreV080.encode(full).contains("\\/data\\/user"))
        states.forEach { assertEquals(it, UpdateStore.decode(UpdateStoreV080.encode(it))) }
    }

    @Test fun stateWrittenNowIsReadUnchangedByV080() {
        states.forEach { assertEquals(it, UpdateStoreV080.decode(UpdateStore.encode(it))) }
    }

    @Test fun stateLeftByTheStoreBuildKeepsOnlyTheObservedVersion() {
        assertEquals(UpdateSaved(observed = 800099), UpdateStore.decode("""{"observed":800099}"""))
        assertEquals(UpdateSaved(), UpdateStore.decode(null))
    }

    @Test fun aGitHubAnswerGivesTheSameReleasesBeforeAndAfterStorage() {
        val answer = checkNotNull(javaClass.getResource("/github-releases.json")).readText()
        val fresh = Releases.parse(answer)
        assertEquals(listOf("v0.8.0", "v0.5.0", "v0.4.0", "v0.1.0-alpha.4"), fresh.map { it.tag })
        assertEquals(ReleasesV080.parse(answer), fresh)
        assertEquals(fresh, Releases.parse(Releases.encode(fresh)))
        assertEquals(fresh, UpdateStore.decode(UpdateStore.encode(UpdateSaved(releases = fresh))).releases)
        assertEquals(fresh, ReleasesV080.parse(Releases.encode(fresh)))
        assertEquals(fresh, Releases.parse(ReleasesV080.encode(fresh)))
    }
}
