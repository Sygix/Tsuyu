/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowServiceManager
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

private const val SEPARATE_SANDBOX = "separate.sandbox.for.the.package.service"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = [SEPARATE_SANDBOX])
class InstalledClientsTest {
    class Installed {
        var packages = emptyList<PackageInfo>()
        var providers = emptyMap<String, ProviderInfo>()
        fun asBinder(): IBinder = Binder()
        fun getPackagesForUid(uid: Int) = packages.filter { it.applicationInfo?.uid == uid }.map { it.packageName }.toTypedArray()
        fun getPackageInfo(name: String, flags: Long, user: Int) = packages.firstOrNull { it.packageName == name }
        fun resolveContentProvider(name: String, flags: Long, user: Int) = providers[name]
        fun getInstalledPackages(flags: Long, user: Int): Any = ReflectionHelpers.callConstructor(
            Class.forName("android.content.pm.ParceledListSlice"), ClassParameter.from(List::class.java, packages),
        )
    }

    private val deadline = Deadline()

    @Before fun install() {
        val service = Class.forName("android.content.pm.IPackageManager").asSubclass(IInterface::class.java)
        ShadowServiceManager.addBinderService("package", service, ReflectionHelpers.createDelegatingProxy(service, installed))
    }
    @After fun stop() = deadline.close()

    @Test fun consentFollowsTheRealSignatureOfTheInstalledApp() {
        val original = app("client", signer = 1)
        val cases = mapOf(
            "unchanged" to listOf(original),
            "updated with the same signature" to listOf(app("client", signer = 1).apply { longVersionCode = 2 }),
            "reinstalled with another signature" to listOf(app("client", signer = 2)),
            "joined by another package" to listOf(original, app("second", signer = 1)),
        )
        val kept = cases.mapValues { (_, now) ->
            installed.packages = listOf(original)
            val access = AccessAuthority(ClientIdentity(deadline)::resolve, MemoryStorage())
            access.decide(CLIENT_UID, true)
            installed.packages = now
            access.allowed(CLIENT_UID)
        }
        assertEquals(cases.keys.associateWith { it == "unchanged" || it == "updated with the same signature" }, kept)
    }

    @Test fun onlyAppsOfThisUserThatAskForTheApiAreClients() {
        installed.packages = listOf(
            app("client"), app("unrelated", permission = "android.permission.INTERNET"), app("silent", permission = null),
            app("elsewhere", uid = 100_000 + CLIENT_UID),
        )
        installed.providers = mapOf("client.shizuku" to provider("client", CLIENT_UID))
        val catalog = ClientCatalog(0)
        assertEquals(listOf("client"), catalog.installed().map { it.name })
        assertEquals(listOf("client"), catalog.forUid(CLIENT_UID).map { it.name })
        assertEquals(emptyList<ClientInstallation>(), catalog.forUid(100_000 + CLIENT_UID))
        val client = requireNotNull(catalog.current("client"))
        assertTrue(catalog.ownsProvider(client))
        for (other in listOf(provider("unrelated", CLIENT_UID), provider("client", CLIENT_UID + 1), null)) {
            installed.providers = listOfNotNull(other).associateBy { "client.shizuku" }
            assertFalse("${other?.packageName} ${other?.applicationInfo?.uid}", catalog.ownsProvider(client))
        }
    }

    private fun app(
        name: String, uid: Int = CLIENT_UID, signer: Int = 1, permission: String? = "moe.shizuku.manager.permission.API_V23",
    ) = PackageInfo().apply {
        packageName = name
        longVersionCode = 1
        applicationInfo = ApplicationInfo().also { it.uid = uid }
        requestedPermissions = permission?.let { arrayOf(it) }
        signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also {
            shadowOf(it).setSignatures(arrayOf(Signature(byteArrayOf(signer.toByte()))))
        }
    }

    private fun provider(owner: String, uid: Int) = ProviderInfo().apply {
        packageName = owner
        applicationInfo = ApplicationInfo().also { it.uid = uid }
    }

    private companion object { val installed = Installed() }
}
