/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.nio.ByteBuffer
import java.util.Locale

@JvmInline
internal value class CatalogRepository private constructor(val id: String) {
    companion object {
        val official = CatalogRepository("sygix/tsuyu-compatible-apps")
        private val githubUrl = Regex("https://github\\.com/(.+)", RegexOption.IGNORE_CASE)
        private val identifier = Regex("[a-z0-9](?:[a-z0-9-]{0,37}[a-z0-9])?/[a-z0-9_.-]{1,100}")

        fun parse(input: String): CatalogRepository? {
            if (input.length > 160) return null
            val text = input.trim()
            if (text.any { it !in '!'..'~' }) return null
            val id = (githubUrl.matchEntire(text)?.groupValues?.get(1) ?: text).lowercase(Locale.ROOT)
            if (!identifier.matches(id) || id.substringAfter('/') in setOf(".", "..")) return null
            return CatalogRepository(id)
        }
    }
}

internal enum class CatalogCategory(val id: String) {
    TOOLS("tools"),
    PERSONALIZATION("personalization"),
}

internal data class CatalogApp(
    val packageName: String,
    val name: String,
    val summary: String,
    val page: URI,
    val category: CatalogCategory,
) {
    val domain: String get() = page.rawAuthority
}

internal enum class CatalogProblem { NETWORK, TIMEOUT, RATE_LIMIT, NOT_PUBLIC, RESPONSE, FEED, STORAGE }
internal class CatalogException(val problem: CatalogProblem, cause: Throwable? = null) : Exception(problem.name, cause)

internal object CatalogFeed {
    const val maxFeedBytes = 256 * 1024
    const val maxEnvelopeBytes = 384 * 1024
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    fun decode(bytes: ByteArray, problem: CatalogProblem): String = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (failure: java.nio.charset.CharacterCodingException) {
        throw CatalogException(problem, failure)
    }

    fun jsonObject(text: String, problem: CatalogProblem): JsonObject = try {
        Json.parseToJsonElement(text) as? JsonObject ?: throw CatalogException(problem)
    } catch (failure: SerializationException) {
        throw CatalogException(problem, failure)
    } catch (failure: IllegalArgumentException) {
        throw CatalogException(problem, failure)
    }

    fun parse(text: String): List<CatalogApp> {
        val feed = jsonObject(text, CatalogProblem.FEED)
        val records = feed["apps"] as? JsonArray ?: invalid()
        if (feed["schemaVersion"] != JsonPrimitive(1) || records.size > 200) invalid()
        val seen = mutableSetOf<String>()
        return records.map { item ->
            val record = item as? JsonObject ?: invalid()
            val id = record.field("packageName", 255)
            if (!packageName.matches(id) || !seen.add(id)) invalid()
            val categoryId = record.field("category", 80)
            val category = CatalogCategory.entries.firstOrNull { it.id == categoryId } ?: invalid()
            CatalogApp(
                id,
                record.field("name", 80),
                record.field("summary", 260),
                page(record.field("url", 1024)),
                category,
            )
        }
    }

    private fun JsonObject.field(name: String, max: Int): String {
        val value = (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content ?: invalid()
        if (value.length > max || value.isBlank() || value.any {
                it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' || it == '\u2028' || it == '\u2029'
            }) invalid()
        return value.trim()
    }

    private fun page(value: String): URI {
        val uri = try {
            URI(value).normalize()
        } catch (_: java.net.URISyntaxException) {
            invalid()
        }
        val host = uri.host ?: invalid()
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.rawUserInfo != null ||
            host.length > 253 || '.' !in host || uri.port !in -1..65535 || uri.port == 0 ||
            uri.rawAuthority.endsWith(':') || uri.path.orEmpty().split('/').any {
                it.substringBefore(';').trimEnd().endsWith(".apk", ignoreCase = true)
            }
        ) invalid()
        val remainder = uri.toASCIIString().substringAfter(uri.rawAuthority)
        val port = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
        val authority = host.lowercase(Locale.ROOT) + port
        val ascii = "https://$authority$remainder"
        if (ascii.length > 1024) invalid()
        return URI(ascii)
    }

    private fun invalid(): Nothing = throw CatalogException(CatalogProblem.FEED)
}
