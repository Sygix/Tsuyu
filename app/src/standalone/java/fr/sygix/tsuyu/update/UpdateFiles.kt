/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import android.content.pm.PackageManager
import fr.sygix.tsuyu.GitHubHttp
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

interface UpdateFiles {
    fun file(release: Release): File
    fun download(release: Release, target: File, cancelled: () -> Boolean): UpdateCause?
    fun verify(release: Release, file: File, installed: Long): UpdateCause?
    fun clean(keep: File? = null)
}

class AndroidUpdateFiles(
    private val context: Context,
    private val agent: String,
    private val client: Call.Factory = Call.Factory { transport.newCall(it) },
) : UpdateFiles {
    private val directory get() = File(context.cacheDir, "update").apply { mkdirs() }

    override fun file(release: Release) = File.createTempFile("tsuyu-${release.code}-", ".apk", directory)

    override fun download(release: Release, target: File, cancelled: () -> Boolean): UpdateCause? {
        var url = release.apk.toHttpUrlOrNull() ?: return UpdateCause.NETWORK
        repeat(MAX_REDIRECTS) {
            if (cancelled()) return UpdateCause.WITHDRAWN
            if (!url.isHttps) return UpdateCause.NETWORK
            val request = Request.Builder().url(url).header("Accept", "application/octet-stream").header("User-Agent", agent).build()
            try {
                client.newCall(request).execute().use { response ->
                    when (response.code) {
                        in 300..399 -> url = response.header("Location")?.let(url::resolve) ?: throw IOException("Redirect without a usable address")
                        200 -> return save(response.body.byteStream(), target, release.size, cancelled)
                        else -> return UpdateCause.NETWORK
                    }
                }
            } catch (timeout: SocketTimeoutException) { target.delete(); return UpdateCause.TIMEOUT }
            catch (failure: IOException) { target.delete(); return UpdateCause.NETWORK }
        }
        return UpdateCause.NETWORK
    }

    private fun save(input: InputStream, target: File, size: Long, cancelled: () -> Boolean): UpdateCause? {
        if (cancelled()) return UpdateCause.WITHDRAWN
        var copied = 0L
        target.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                if (cancelled()) return UpdateCause.WITHDRAWN
                val count = input.read(buffer)
                if (count < 0) return null
                copied += count
                if (copied > size) return UpdateCause.SIZE
                output.write(buffer, 0, count)
            }
        }
    }

    override fun verify(release: Release, file: File, installed: Long): UpdateCause? {
        if (file.length() != release.size) return UpdateCause.SIZE
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        if (digest.digest().toHexString() != release.sha256) return UpdateCause.DIGEST
        val manager = context.packageManager
        val archive = manager.getPackageArchiveInfo(file.path, ARCHIVE_FLAGS) ?: return UpdateCause.PACKAGE
        if (archive.packageName != context.packageName) return UpdateCause.PACKAGE
        if (archive.longVersionCode != release.code || archive.longVersionCode <= installed) return UpdateCause.VERSION
        val expected = manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.toSet()
        val found = archive.signingInfo?.apkContentsSigners?.toSet()
        return if (!expected.isNullOrEmpty() && expected == found) null else UpdateCause.CERTIFICATE
    }

    override fun clean(keep: File?) {
        directory.listFiles()?.filter { it != keep }?.forEach { it.delete() }
    }

    companion object {
        @Suppress("DEPRECATION")
        private val ARCHIVE_FLAGS = if (android.os.Build.VERSION.SDK_INT < 29) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            else PackageManager.GET_SIGNING_CERTIFICATES
        private const val MAX_REDIRECTS = 5
        internal val transport by lazy { GitHubHttp.client.newBuilder().readTimeout(15, TimeUnit.SECONDS).build() }
    }
}
