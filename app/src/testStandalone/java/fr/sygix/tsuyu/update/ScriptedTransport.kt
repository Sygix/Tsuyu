/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

internal class Answer(
    val code: Int = 200,
    val body: InputStream = InputStream.nullInputStream(),
    val headers: Map<String, String> = emptyMap(),
    val failure: IOException? = null,
    val onSent: () -> Unit = {},
)

internal class Sent(val url: String, private val headers: Map<String, String>) {
    fun header(name: String) = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

internal class ScriptedTransport(vararg answers: Answer) {
    private val remaining = ArrayDeque(answers.toList())
    val sent = mutableListOf<Sent>()

    private fun answer(request: Sent): Answer {
        sent += request
        return remaining.removeFirst().also { answer ->
            answer.onSent()
            answer.failure?.let { throw it }
        }
    }

    val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val answer = answer(Sent(request.url.toString(), request.headers.toMap()))
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(answer.code).message("")
            .headers(answer.headers.toHeaders()).body(answer.body.source().buffer().asResponseBody()).build()
    }.build()

    fun open(url: URL): HttpsURLConnection = object : HttpsURLConnection(url) {
        private val answer by lazy {
            check(!instanceFollowRedirects && connectTimeout == 10_000 && readTimeout > 0)
            answer(Sent(url.toString(), requestProperties.mapValues { it.value.last() }))
        }
        override fun getResponseCode() = answer.code
        override fun getInputStream() = answer.body
        override fun getHeaderField(name: String) = Sent("", answer.headers).header(name)
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getCipherSuite() = ""
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }
}

internal class FailingBody(private val content: ByteArray, private val failure: IOException) : InputStream() {
    private var served = false
    override fun read(): Int = throw UnsupportedOperationException()
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (served) throw failure
        served = true
        content.copyInto(buffer, offset)
        return content.size
    }
}
