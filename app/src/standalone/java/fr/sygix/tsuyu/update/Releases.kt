/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class Release(
    val tag: String,
    val version: String,
    val code: Long,
    val prerelease: Boolean,
    val apk: String,
    val size: Long,
    val sha256: String,
    val page: String,
)

internal val updateJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    coerceInputValues = true
}

@Serializable
private data class GitHubRelease(
    @SerialName("tag_name") val tag: String = "",
    val draft: Boolean = true,
    val prerelease: Boolean = false,
    @SerialName("html_url") val page: String = "",
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
private data class GitHubAsset(
    val name: String = "",
    val state: String = "",
    val size: Long = -1,
    val digest: String = "",
    @SerialName("browser_download_url") val url: String = "",
)

object Releases {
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

    fun parse(json: String): List<Release> = updateJson.decodeFromString<List<GitHubRelease>>(json).mapNotNull(::eligible)

    private fun eligible(item: GitHubRelease): Release? {
        if (item.draft) return null
        val code = versionCode(item.tag) ?: return null
        val version = item.tag.removePrefix("v")
        val asset = item.assets.singleOrNull { it.name == versionedAsset(version) }
            ?: item.assets.singleOrNull { it.name == ASSET } ?: return null
        val digest = asset.digest.removePrefix("sha256:")
        if (asset.state != "uploaded" || asset.size !in 1..MAX_SIZE || !digest.matches(Regex("[a-f0-9]{64}"))) return null
        if (!asset.url.startsWith("https://") || !item.page.startsWith("https://")) return null
        return Release(item.tag, version, code, item.prerelease || '-' in item.tag, asset.url, asset.size, digest, item.page)
    }

    fun offer(releases: List<Release>, installed: Long, prereleases: Boolean): Release? =
        releases.filter { it.code > installed && (prereleases || !it.prerelease) }.maxByOrNull { it.code }

    fun encode(releases: List<Release>): String = updateJson.encodeToString(releases.map { release ->
        GitHubRelease(release.tag, draft = false, release.prerelease, release.page, listOf(
            GitHubAsset(ASSET, "uploaded", release.size, "sha256:${release.sha256}", release.apk),
        ))
    })
}
