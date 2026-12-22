/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.adb

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.math.BigInteger
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyPairGeneratorSpi
import java.security.NoSuchAlgorithmException
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.spec.AlgorithmParameterSpec
import java.security.spec.RSAKeyGenParameterSpec
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger

class AdbKeyStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "key") }

    @Test fun damagedKeysAreReplacedOnceByASavedKey() {
        val valid = rsa(65537).private.encoded
        val damaged = mapOf(
            "undecodable" to byteArrayOf(1, 2, 3),
            "truncated" to valid.copyOf(valid.size / 2),
            "exponent 3" to rsa(3).private.encoded,
        )
        for ((name, content) in damaged) {
            file.writeBytes(content)
            val created = AdbKeyStore(file).load().publicKey()
            val saved = file.readBytes()
            assertFalse(name, content.contentEquals(saved))
            assertArrayEquals(name, created, AdbKeyStore(file).load().publicKey())
            assertArrayEquals(name, saved, file.readBytes())
            assertEquals(name, listOf("key"), folder.root.list()?.toList())
        }
    }

    @Test fun validKeySurvivesReload() {
        val created = AdbKeyStore(file).load().publicKey()
        val saved = file.readBytes()
        assertArrayEquals(created, AdbKeyStore(file).load().publicKey())
        assertArrayEquals(saved, file.readBytes())
    }

    @Test fun unreadableFileIsKept() {
        Files.createSymbolicLink(file.toPath(), file.toPath())
        assertThrows(FileSystemException::class.java) { AdbKeyStore(file).load() }
        assertTrue(Files.isSymbolicLink(file.toPath()))
    }

    @Test fun missingRsaProviderKeepsTheKey() {
        val saved = rsa(65537).private.encoded
        file.writeBytes(saved)
        val generations = AtomicInteger()
        withGenerator({ generations.incrementAndGet() }, decoding = false) {
            assertThrows(NoSuchAlgorithmException::class.java) { AdbKeyStore(file).load() }
        }
        assertEquals(0, generations.get())
        assertArrayEquals(saved, file.readBytes())
    }

    @Test fun concurrentLoadsShareOneNewKey() {
        for (content in listOf(null, byteArrayOf(1, 2, 3))) {
            file.delete()
            content?.let(file::writeBytes)
            val generations = AtomicInteger()
            val release = CountDownLatch(1)
            withGenerator({ generations.incrementAndGet(); check(release.await(LIMIT, SECONDS)) { "Generation not released" } }) {
                val first = FutureTask { AdbKeyStore(file).load().publicKey() }
                val second = FutureTask { AdbKeyStore(file).load().publicKey() }
                val waiting = Thread(second)
                try {
                    Thread(first).start()
                    await("The first load did not generate a key") { generations.get() == 1 || first.isDone }
                    waiting.start()
                    await("The second load did not reach the lock") {
                        waiting.state == Thread.State.BLOCKED || generations.get() == 2 || second.isDone
                    }
                } finally { release.countDown() }
                val key = first.get(LIMIT, SECONDS)
                assertArrayEquals(key, second.get(LIMIT, SECONDS))
                assertArrayEquals(key, AdbKeyStore(file).load().publicKey())
            }
            assertEquals(1, generations.get())
        }
    }

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + SECONDS.toNanos(LIMIT)
        while (!condition()) {
            if (System.nanoTime() > deadline) fail(message)
            Thread.yield()
        }
    }

    private fun rsa(exponent: Long): KeyPair = KeyPairGenerator.getInstance("RSA").apply {
        initialize(RSAKeyGenParameterSpec(2048, BigInteger.valueOf(exponent)))
    }.generateKeyPair()

    private fun withGenerator(generating: () -> Unit, decoding: Boolean = true, block: () -> Unit) {
        val removed = if (decoding) emptyList() else
            Security.getProviders().withIndex().filter { it.value.getService("KeyFactory", "RSA") != null }
        val generator = KeyPairGenerator.getInstance("RSA")
        val provider = GeneratorProvider(generator, generating)
        try {
            removed.forEach { Security.removeProvider(it.value.name) }
            Security.insertProviderAt(provider, 1)
            block()
        } finally {
            Security.removeProvider(provider.name)
            removed.forEach { Security.insertProviderAt(it.value, it.index + 1) }
        }
    }

    private class GeneratorProvider(generator: KeyPairGenerator, generating: () -> Unit) : Provider("TestGenerator", 1.0, "") {
        init {
            putService(object : Service(this, "KeyPairGenerator", "RSA", "TestGenerator", null, null) {
                override fun newInstance(parameter: Any?) = object : KeyPairGeneratorSpi() {
                    override fun initialize(size: Int, random: SecureRandom?) = generator.initialize(size)
                    override fun initialize(parameters: AlgorithmParameterSpec, random: SecureRandom?) = generator.initialize(parameters)
                    override fun generateKeyPair(): KeyPair { generating(); return generator.generateKeyPair() }
                }
            })
        }
    }

    private companion object { const val LIMIT = 60L }
}
