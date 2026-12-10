/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import rikka.hidden.compat.PackageManagerApis

internal data class ClientInstallation(
    val name: String,
    val uid: Int,
    val installed: Long,
    val updated: Long,
    val version: Long,
) {
    val key get() = "$name:$uid:$installed:$updated:$version"

    companion object {
        fun from(info: PackageInfo) = ClientInstallation(
            info.packageName, requireNotNull(info.applicationInfo).uid,
            info.firstInstallTime, info.lastUpdateTime, info.longVersionCode,
        )
    }
}

internal class ClientCatalog(val userId: Int) {
    fun installed(): List<ClientInstallation> =
        requireNotNull(PackageManagerApis.getInstalledPackages(PERMISSIONS, userId)).list.mapNotNull(::candidate)

    fun forUid(uid: Int): List<ClientInstallation> {
        if (uid / PER_USER_RANGE != userId) return emptyList()
        return PackageManagerApis.getPackagesForUid(uid).orEmpty().mapNotNull(::current).filter { it.uid == uid }
    }

    fun current(name: String): ClientInstallation? =
        PackageManagerApis.getPackageInfo(name, PERMISSIONS, userId)?.let(::candidate)

    fun ownsProvider(client: ClientInstallation): Boolean =
        PackageManagerApis.resolveContentProvider("${client.name}.shizuku", 0L, userId)?.let {
            it.packageName == client.name && it.applicationInfo.uid == client.uid
        } == true

    private fun candidate(info: PackageInfo): ClientInstallation? =
        if (info.requestedPermissions?.contains(API_PERMISSION) == true) {
            ClientInstallation.from(info).takeIf { it.uid / PER_USER_RANGE == userId }
        } else null

    private companion object {
        val PERMISSIONS = PackageManager.GET_PERMISSIONS.toLong()
        const val API_PERMISSION = "moe.shizuku.manager.permission.API_V23"
        const val PER_USER_RANGE = 100_000
    }
}
