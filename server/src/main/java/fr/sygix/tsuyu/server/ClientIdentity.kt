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
import fr.sygix.tsuyu.ipc.ManagerContract.userIdOf
import rikka.hidden.compat.PackageManagerApis
import rikka.hidden.compat.ActivityManagerApis
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

internal data class InstalledClientGroup(val access: AccessGroup, val installations: Map<String, ClientInstallation>)

internal class ClientIdentity(private val deadline: Deadline, private val lookup: ((Int) -> AccessGroup)? = null) {
    private val verified = mutableMapOf<Int, AccessGroup>()
    @Volatile private var observing = false
    @Synchronized fun invalidate() { verified.clear() }
    fun packageObservation(
        userId: Int,
        changed: () -> Unit,
        failed: (Exception) -> Unit = {},
        packageChanged: (Intent) -> Unit = {},
        register: (BroadcastReceiver, IntentFilter, Int) -> Unit = { receiver, filter, user ->
            ActivityManagerApis.registerReceiver("com.android.shell", null, null, receiver, filter, null, user, 0)
            Unit
        },
    ): () -> Boolean {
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
        val claimed = AtomicBoolean()
        return {
            if (!observing) {
                try {
                    deadline.call(Deadline.Use.IDENTITY) {
                        if (claimed.compareAndSet(false, true)) {
                            try {
                                register(receiver, filter, userId)
                                observing = true
                            } finally { claimed.set(observing) }
                        }
                    }
                } catch (cancelled: InterruptedException) {
                    throw cancelled
                } catch (failure: Exception) {
                    android.util.Log.e("TsuyuServer", "Package watch unavailable; identities are resolved on every call", failure)
                    failed(failure)
                }
            }
            observing
        }
    }
    @Synchronized fun resolve(uid: Int): AccessGroup {
        if (!observing) return inspect(uid).access
        return verified.getOrPut(uid) { inspect(uid).access }
    }
    fun refresh(uid: Int): InstalledClientGroup {
        synchronized(this) { verified.remove(uid) }
        return inspect(uid)
    }
    fun inspect(uid: Int): InstalledClientGroup = lookup?.invoke(uid)?.let { group ->
        InstalledClientGroup(group, group.members.keys.associateWith { ClientInstallation(it, uid, 0, 0, 0) })
    } ?: deadline.call(Deadline.Use.IDENTITY) {
        val packages = requireNotNull(PackageManagerApis.getPackagesForUid(uid))
        val installations = mutableMapOf<String, ClientInstallation>()
        val members = packages.associateWith { name ->
            val info = requireNotNull(PackageManagerApis.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES.toLong(), userIdOf(uid)))
            val installation = ClientInstallation.from(info)
            check(installation.uid == uid)
            installations[name] = installation
            requireNotNull(info.signingInfo).apkContentsSigners.map {
                MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).toHexString()
            }.sorted().joinToString(":")
        }
        InstalledClientGroup(AccessGroup(uid, members), installations)
    }
}
