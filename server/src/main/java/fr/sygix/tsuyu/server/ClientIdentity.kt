/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.pm.PackageManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import rikka.hidden.compat.PackageManagerApis
import rikka.hidden.compat.ActivityManagerApis
import java.security.MessageDigest

internal data class InstalledClientGroup(val access: AccessGroup, val installations: Map<String, ClientInstallation>)

internal class ClientIdentity(private val deadline: Deadline, private val lookup: ((Int) -> AccessGroup)? = null) {
    private val verified = mutableMapOf<Int, AccessGroup>()
    private var observing = false
    @Synchronized fun invalidate() { verified.clear() }
    fun observe(
        userId: Int,
        changed: () -> Unit,
        failed: (Exception) -> Unit = {},
        packageChanged: (Intent) -> Unit = {},
        register: (BroadcastReceiver, IntentFilter, Int) -> Unit = { receiver, filter, user ->
            ActivityManagerApis.registerReceiver("com.android.shell", null, null, receiver, filter, null, user, 0)
            Unit
        },
    ) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent) {
                invalidate()
                changed()
                packageChanged(intent)
            }
        }
        try { deadline.call(Deadline.Use.IDENTITY) { register(receiver, filter, userId) } }
        catch (failure: Exception) {
            android.util.Log.e("TsuyuServer", "Package watch unavailable; identities are resolved on every call", failure)
            failed(failure)
            return
        }
        synchronized(this) { observing = true }
    }
    @Synchronized fun resolve(uid: Int): AccessGroup {
        if (observing) verified[uid]?.let { return it }
        return inspect(uid).access.also { if (observing) verified[uid] = it }
    }
    fun inspect(uid: Int): InstalledClientGroup = lookup?.invoke(uid)?.let { group ->
        InstalledClientGroup(group, group.members.keys.associateWith { ClientInstallation(it, uid, 0, 0, 0) })
    } ?: deadline.call(Deadline.Use.IDENTITY) {
        val packages = requireNotNull(PackageManagerApis.getPackagesForUid(uid))
        val installations = mutableMapOf<String, ClientInstallation>()
        val members = packages.associateWith { name ->
            val info = requireNotNull(PackageManagerApis.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES.toLong(), uid / 100000))
            val installation = ClientInstallation.from(info)
            check(installation.uid == uid)
            installations[name] = installation
            requireNotNull(info.signingInfo).apkContentsSigners.map {
                MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { byte -> "%02x".format(byte) }
            }.sorted().joinToString(":")
        }
        InstalledClientGroup(AccessGroup(uid, members), installations)
    }
}
