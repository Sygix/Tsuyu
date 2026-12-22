/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.Context
import android.provider.Settings

object RestartEvents {
    fun workName(event: String): String {
        require(event.matches(Regex("boot:[0-9]+|update:[0-9]+:[0-9]+")))
        return "tsuyu-restart:$event"
    }
    fun boot(context: Context): String = boot(bootCount(context))
    fun update(context: Context): String = update(bootCount(context), updateTime(context))
    fun current(event: String, bootCount: Int, updateTime: Long): Boolean =
        event == boot(bootCount) || event == update(bootCount, updateTime)
    fun now(context: Context, event: String): Boolean = current(event, bootCount(context), updateTime(context))
    fun bootCount(context: Context, missing: Int): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, missing)

    private fun boot(count: Int) = "boot:$count"
    private fun update(count: Int, time: Long) = "update:$count:$time"
    private fun bootCount(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
    private fun updateTime(context: Context) = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
}
