/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.adb

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPrivateKey
import java.math.BigInteger
import java.security.spec.InvalidKeySpecException
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec

class AdbKeyStore(private val file: File) {
    fun load(): AdbKey = synchronized(lock) { AdbKey(read() ?: create()) }

    private fun read(): KeyPair? {
        val path = file.toPath()
        val bytes = try {
            if (Files.size(path) !in 1..4096) return null
            Files.readAllBytes(path)
        } catch (_: NoSuchFileException) { return null }
        val factory = KeyFactory.getInstance("RSA")
        val private = try { factory.generatePrivate(PKCS8EncodedKeySpec(bytes)) as RSAPrivateKey }
        catch (_: InvalidKeySpecException) { return null }
        val public = factory.generatePublic(RSAPublicKeySpec(private.modulus, BigInteger.valueOf(65537)))
        return KeyPair(public, private).takeIf(::matches)
    }

    private fun matches(pair: KeyPair): Boolean {
        val challenge = "Tsuyu ADB key verification".toByteArray(Charsets.UTF_8)
        val signed = Signature.getInstance("SHA256withRSA").apply {
            initSign(pair.private)
            update(challenge)
        }.sign()
        return Signature.getInstance("SHA256withRSA").run {
            initVerify(pair.public)
            update(challenge)
            verify(signed)
        }
    }

    private fun create(): KeyPair {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val temporary = File(file.parentFile, file.name + ".new")
        try {
            FileOutputStream(temporary).use { it.write(pair.private.encoded); it.fd.sync() }
            check(temporary.setReadable(false, false) && temporary.setWritable(false, false))
            check(temporary.setReadable(true, true) && temporary.setWritable(true, true))
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally { if (temporary.exists()) check(temporary.delete()) }
        return pair
    }

    private companion object { val lock = Any() }
}
