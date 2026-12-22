/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import fr.sygix.tsuyu.GitHubHttp
import fr.sygix.tsuyu.bytesWithin
import fr.sygix.tsuyu.quotaSpent
import fr.sygix.tsuyu.retryAfter
import okhttp3.Call
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException

enum class UpdateCause { NETWORK, TIMEOUT, UNREADABLE, LIMITED, WITHDRAWN, SIZE, DIGEST, PACKAGE, VERSION, CERTIFICATE, INSTALLER, INSTALL_UNCONFIRMED, STORAGE, SERVICE, PREPARATION, BUSY }

sealed interface Fetch {
    data class Found(val releases: List<Release>) : Fetch
    data class Limited(val retryAt: Long) : Fetch
    data class Failed(val cause: UpdateCause) : Fetch
}

fun interface ReleaseSource {
    fun fetch(): Fetch
}

class GitHubReleases(
    private val agent: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val client: Call.Factory = Call.Factory { GitHubHttp.client.newCall(it) },
) : ReleaseSource {
    override fun fetch(): Fetch {
        val request = GitHubHttp.request(URL_RELEASES)
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", agent)
            .build()
        return try {
            client.newCall(request).execute().use(::read)
        } catch (timeout: SocketTimeoutException) { Fetch.Failed(UpdateCause.TIMEOUT) }
        catch (failure: IOException) { Fetch.Failed(UpdateCause.NETWORK) }
    }

    private fun read(response: Response): Fetch = when (response.code) {
        200 -> {
            val body = response.bytesWithin(MAX_BODY_BYTES)?.toString(Charsets.UTF_8) ?: return Fetch.Failed(UpdateCause.UNREADABLE)
            try { Fetch.Found(Releases.parse(body)) } catch (unreadable: IllegalArgumentException) { Fetch.Failed(UpdateCause.UNREADABLE) }
        }
        403, 429 -> if (response.code == 429 || response.quotaSpent) Fetch.Limited(retryAt(response)) else Fetch.Failed(UpdateCause.NETWORK)
        else -> Fetch.Failed(UpdateCause.NETWORK)
    }

    private fun retryAt(response: Response): Long {
        response.retryAfter?.toLongOrNull()?.let { return clock() + it * 1000 }
        response.header("X-RateLimit-Reset")?.toLongOrNull()?.let { return it * 1000 }
        return clock() + 3_600_000
    }

    companion object {
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024
        const val URL_RELEASES = "https://api.github.com/repos/Sygix/Tsuyu/releases?per_page=30"
    }
}
