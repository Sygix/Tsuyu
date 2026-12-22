/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import org.json.JSONArray
import org.json.JSONObject

internal object ReleasesV080 {
    const val ASSET = "tsuyu.apk"
    const val MAX_SIZE = 200L * 1024 * 1024
    private val TAG = Regex("""v(\d{1,2})\.(\d{1,3})\.(\d{1,3})(?:-(alpha|beta|rc)\.?(\d{1,2}))?""")

    fun versionedAsset(version: String) = "tsuyu-$version-standalone.apk"

    fun versionCode(tag: String): Long? {
        val (major, minor, patch, stage, n) = TAG.matchEntire(tag)?.destructured ?: return null
        if (major.toInt() > 20) return null
        val suffix = if (stage.isEmpty()) 99 else {
            if (n.toInt() > 29) return null
            mapOf("alpha" to 0, "beta" to 30, "rc" to 60).getValue(stage) + n.toInt()
        }
        return major.toLong() * 100_000_000 + minor.toLong() * 100_000 + patch.toLong() * 100 + suffix
    }

    fun parse(json: String): List<Release> {
        val items = JSONArray(json)
        return (0 until items.length()).mapNotNull { index -> eligible(items.getJSONObject(index)) }
    }

    private fun eligible(item: JSONObject): Release? {
        if (item.optBoolean("draft", true)) return null
        val tag = item.optString("tag_name")
        val code = versionCode(tag) ?: return null
        val assets = item.optJSONArray("assets") ?: return null
        val candidates = (0 until assets.length()).map { assets.getJSONObject(it) }
        val asset = candidates.singleOrNull { it.optString("name") == versionedAsset(tag.removePrefix("v")) }
            ?: candidates.singleOrNull { it.optString("name") == ASSET } ?: return null
        val url = asset.optString("browser_download_url")
        val size = asset.optLong("size", -1)
        val digest = asset.optString("digest").removePrefix("sha256:")
        val page = item.optString("html_url")
        if (asset.optString("state") != "uploaded" || size !in 1..MAX_SIZE || !digest.matches(Regex("[a-f0-9]{64}"))) return null
        if (!url.startsWith("https://") || !page.startsWith("https://")) return null
        return Release(tag, tag.removePrefix("v"), code, item.optBoolean("prerelease") || '-' in tag, url, size, digest, page)
    }

    fun encode(releases: List<Release>): String = JSONArray(releases.map { release ->
        JSONObject().put("tag_name", release.tag).put("draft", false).put("prerelease", release.prerelease).put("html_url", release.page)
            .put("assets", JSONArray().put(JSONObject().put("name", ASSET).put("state", "uploaded").put("size", release.size)
                .put("digest", "sha256:${release.sha256}").put("browser_download_url", release.apk)))
    }).toString()
}

internal object UpdateStoreV080 {
    fun encode(saved: UpdateSaved): String = JSONObject().apply {
        put("auto", saved.auto); put("prereleases", saved.prereleases)
        saved.checkedAt?.let { put("checkedAt", it) }
        saved.result?.let { put("result", it) }
        put("retryAt", saved.retryAt)
        put("releases", ReleasesV080.encode(saved.releases))
        saved.pending?.let { put("pending", JSONObject().put("code", it.code).put("version", it.version).put("path", it.path).put("verifiedAt", it.verifiedAt).put("boot", it.boot)) }
        saved.target?.let { put("target", it) }
        saved.targetVersion?.let { put("targetVersion", it) }
        put("noticeShown", saved.noticeShown)
        saved.observed?.let { put("observed", it) }
        saved.session?.let { put("session", JSONObject().put("id", it.id).put("code", it.code).put("committing", it.committing)) }
    }.toString()

    fun decode(value: String?): UpdateSaved {
        if (value == null) return UpdateSaved()
        val json = JSONObject(value)
        return UpdateSaved(
            auto = json.optBoolean("auto"),
            prereleases = json.optBoolean("prereleases"),
            checkedAt = if (json.has("checkedAt")) json.getLong("checkedAt") else null,
            result = json.optString("result").takeIf { it.isNotEmpty() },
            retryAt = json.optLong("retryAt"),
            releases = ReleasesV080.parse(json.optString("releases", "[]")),
            pending = json.optJSONObject("pending")?.let { Pending(it.getLong("code"), it.getString("version"), it.getString("path"), it.getLong("verifiedAt"), it.getInt("boot")) },
            target = if (json.has("target")) json.getLong("target") else null,
            targetVersion = json.optString("targetVersion").takeIf { it.isNotEmpty() },
            noticeShown = json.optBoolean("noticeShown", true),
            observed = if (json.has("observed")) json.getLong("observed") else null,
            session = json.optJSONObject("session")?.let { StagedUpdate(it.getInt("id"), it.getLong("code"), it.optBoolean("committing")) },
        )
    }
}
