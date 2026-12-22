/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import kotlinx.serialization.SerializationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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

    @Test fun aReleaseLackingOneFieldIsReadAsByV080() {
        val released = ReleasesV080.encode(listOf(stable))
        fun assertRead(eligible: Boolean, edit: (release: JSONObject, asset: JSONObject) -> Unit) {
            val release = JSONArray(released).getJSONObject(0)
            edit(release, release.getJSONArray("assets").getJSONObject(0))
            val text = JSONArray().put(release).put(JSONArray(ReleasesV080.encode(listOf(preview))).getJSONObject(0)).toString()
            assertEquals(text, if (eligible) listOf(stable, preview) else listOf(preview), Releases.parse(text))
            assertEquals(text, ReleasesV080.parse(text), Releases.parse(text))
        }
        listOf("tag_name", "draft", "prerelease", "html_url", "assets").forEach { field ->
            assertRead(field == "prerelease") { release, _ -> release.remove(field) }
            assertRead(field == "prerelease") { release, _ -> release.put(field, JSONObject.NULL) }
        }
        listOf("name", "state", "size", "digest", "browser_download_url").forEach { field ->
            assertRead(false) { _, asset -> asset.remove(field) }
            assertRead(false) { _, asset -> asset.put(field, JSONObject.NULL) }
        }
    }

    @Test fun aStateLackingOneFieldIsReadAsByV080() {
        val expected = mapOf(
            "auto" to full.copy(auto = false),
            "prereleases" to full.copy(prereleases = false),
            "checkedAt" to full.copy(checkedAt = null),
            "result" to full.copy(result = null),
            "retryAt" to full.copy(retryAt = 0),
            "releases" to full.copy(releases = emptyList()),
            "pending" to full.copy(pending = null),
            "target" to full.copy(target = null),
            "targetVersion" to full.copy(targetVersion = null),
            "noticeShown" to full.copy(noticeShown = true),
            "observed" to full.copy(observed = null),
            "session" to full.copy(session = null),
        )
        assertEquals(expected.keys, stored().keys().asSequence().toSet())
        expected.forEach { (field, state) ->
            val text = stored().apply { remove(field) }.toString()
            assertEquals(field, state, UpdateStore.decode(text))
            assertEquals(field, UpdateStoreV080.decode(text), UpdateStore.decode(text))
        }
        val uncommitted = stored().apply { getJSONObject("session").remove("committing") }.toString()
        assertEquals(full.copy(session = StagedUpdate(42, stable.code)), UpdateStore.decode(uncommitted))
    }

    @Test fun aPendingOrSessionLackingARequiredFieldIsUnreadableAsInV080() {
        val required = listOf("code", "version", "path", "verifiedAt", "boot").map { "pending" to it } + listOf("id", "code").map { "session" to it }
        required.forEach { (part, field) ->
            val text = stored().apply { getJSONObject(part).remove(field) }.toString()
            assertThrows(JSONException::class.java) { UpdateStoreV080.decode(text) }
            assertUnreadableState(text)
        }
    }

    @Test fun unknownFieldsAndResultsAreAccepted() {
        val text = stored().apply {
            put("later", JSONObject().put("a", JSONArray().put(1)))
            getJSONObject("pending").put("later", true)
            getJSONObject("session").put("later", "x")
            put("result", "LATER_RESULT")
        }.toString()
        assertEquals(full.copy(result = "LATER_RESULT"), UpdateStore.decode(text))
    }

    @Test fun textThatIsNotTheExpectedJsonIsUnreadable() {
        listOf("", "<html></html>", "{oops", "{}", "[1]", "[null]", """[{"assets":[1]}]""").forEach(::assertUnreadableReleases)
        listOf("", "{oops", "[]", """{"releases":"{oops"}""").forEach(::assertUnreadableState)
    }

    @Test fun damagedValuesFollowTheAcceptedDifferences() {
        assertUnreadableReleases("""[{"tag_name":"v0.9.0","draft":{}}]""")
        assertUnreadableState("""{"retryAt":[]}""")
        assertUnreadableReleases("""[{"tag_name":9}]""")
        assertUnreadableState("""{"result":true}""")
        assertUnreadableReleases("""[{"assets":[{"size":1.5}]}]""")
        assertUnreadableState("""{"retryAt":1.5}""")
        assertEquals(UpdateSaved(), UpdateStore.decode("""{"result":null,"targetVersion":null}"""))
        assertUnreadableState("""{"pending":1}""")
        assertUnreadableState("""{"session":"x"}""")
    }

    private fun stored() = JSONObject(UpdateStoreV080.encode(full))

    private fun assertUnreadableState(text: String) {
        assertThrows(text, SerializationException::class.java) { UpdateStore.decode(text) }
    }

    private fun assertUnreadableReleases(text: String) {
        assertThrows(text, SerializationException::class.java) { Releases.parse(text) }
    }
}
