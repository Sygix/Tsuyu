/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.clients.installedApp
import fr.sygix.tsuyu.clients.readableLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessAppTest {
    private val packages = ApplicationProvider.getApplicationContext<Application>().packageManager

    private fun read(label: String): Pair<String, String> {
        shadowOf(packages).installPackage(PackageInfo().apply {
            packageName = "org.example.client"
            applicationInfo = ApplicationInfo().apply { packageName = "org.example.client"; nonLocalizedLabel = label }
        })
        assertEquals(packages.accessApp("org.example.client").name, packages.installedApp("org.example.client")?.label)
        return packages.accessApp("org.example.client").let { it.name to it.packageName }
    }

    @Test fun aLabelIsOneCleanParagraphWithItsPackageName() {
        assertEquals("Flicky TV" to "org.example.client", read("  Flicky\n\r\t\u2028\u2029 TV\u0000\u0007 "))
        assertEquals("Flicky VT" to "org.example.client", read("\u202eFlicky\u202c \u2066VT\u2069\u200e\u200f\u061c\u200b\ufeff"))
        assertEquals("می\u200cخواهم 📺" to "org.example.client", read("می\u200cخواهم 📺"))
    }

    @Test fun aBlankLabelLeavesThePackageNameAlone() {
        for (label in listOf("", " \n ", "\u202e\u200b", "\u200d\u200c", "\u3164\u2800", "\ufe0f")) {
            assertEquals("org.example.client" to "org.example.client", read(label))
            assertNull(readableLabel(label))
        }
        assertEquals("missing.client", packages.accessApp("missing.client").name)
    }

    @Test fun anEndlessLabelIsCutBetweenCharacters() {
        assertEquals("a".repeat(80), readableLabel("a".repeat(80)))
        assertEquals("📺".repeat(80) + "…", readableLabel("📺".repeat(5_000)))
    }
}
