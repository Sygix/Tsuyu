/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateVerificationTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val packages = shadowOf(context.packageManager)
    private val release = Release(
        "v0.9.0", "0.9.0", 900_099, false, "https://example.org/tsuyu.apk", 3,
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "https://example.org/v0.9.0",
    )

    @Test fun onlyTheAnnouncedNewerTsuyuWithTheInstalledCertificateIsAccepted() {
        val apk = folder.newFile().apply { writeText("abc") }
        fun verify(archive: PackageInfo, installed: Long = 800_099, own: SigningInfo? = signedBy(1)): UpdateCause? {
            packages.getInternalMutablePackageInfo(context.packageName).signingInfo = own
            packages.setPackageArchiveInfo(apk.path, archive)
            return AndroidUpdateFiles(context, "Tsuyu/0.8.0").verify(release, apk, installed)
        }
        val cases = mapOf(
            "announced update" to (null to verify(archive())),
            "another app" to (UpdateCause.PACKAGE to verify(archive(name = "other"))),
            "another version than announced" to (UpdateCause.VERSION to verify(archive(code = release.code + 1))),
            "version already installed" to (UpdateCause.VERSION to verify(archive(), installed = release.code)),
            "older than installed" to (UpdateCause.VERSION to verify(archive(), installed = release.code + 1)),
            "another certificate" to (UpdateCause.CERTIFICATE to verify(archive(signers = signedBy(2)))),
            "one more certificate" to (UpdateCause.CERTIFICATE to verify(archive(signers = signedBy(1, 2)))),
            "no certificate" to (UpdateCause.CERTIFICATE to verify(archive(signers = null))),
            "no certificate on either side" to (UpdateCause.CERTIFICATE to verify(archive(signers = null), own = null)),
        )
        assertEquals(cases.mapValues { it.value.first }, cases.mapValues { it.value.second })
    }

    private fun archive(name: String = context.packageName, code: Long = release.code, signers: SigningInfo? = signedBy(1)) =
        PackageInfo().apply { packageName = name; longVersionCode = code; signingInfo = signers }

    private fun signedBy(vararg certificates: Int): SigningInfo = Shadow.newInstanceOf(SigningInfo::class.java).also { info ->
        shadowOf(info).setSignatures(certificates.map { Signature(byteArrayOf(it.toByte())) }.toTypedArray())
    }
}
