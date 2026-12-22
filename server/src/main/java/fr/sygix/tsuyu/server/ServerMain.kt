/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Process
import android.system.Os
import android.util.Log
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess
import rikka.hidden.compat.PackageManagerApis

object ServerMain {
    private const val PACKAGE = "fr.sygix.tsuyu"
    @JvmStatic fun main(args: Array<String>) {
        try { run(args) } catch (error: Throwable) {
            val generation = args.getOrNull(2)?.takeIf(ServerArgs::isIdentifier)
            if (generation != null) println("TSUYU_FAILED_$generation")
            Log.e("TsuyuServer", "Startup failed", error)
            exitProcess(1)
        }
    }
    internal fun socketName(userId: Int, token: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        return "$PACKAGE.server.$userId." + digest.joinToString("") { "%02x".format(it) }.take(32)
    }
    private fun run(arguments: Array<String>) {
        check(Os.getuid() == 2000) { "Shell uid required" }
        val args = ServerArgs.parse(arguments)
        HiddenApiAccess.enable()
        val deadline = Deadline()
        val handoff = ServerHandoff(args, deadline)
        val socket = handoff.claim() ?: return deadline.close()
        val context = systemContext()
        val managerUid = managerUid(args, deadline)
        val graph = ServerGraph(args, managerUid, context, deadline)
        val watch = watchPackage(args, managerUid, deadline)
        val link = ManagerLink(
            args.generation, deadline, graph.ready,
            send = { generation, observationFailed ->
                graph.bridge.publish(graph.binder, args.token, generation, observationFailed)
            },
            reconcile = watch::reconcile,
            observationFailed = graph.delivery::processObservationFailed,
            reloadAccess = { graph.identities.invalidate(); graph.access.reload() },
            reportFailure = graph::reportFailure,
            changed = graph.diagnosticsChanges::changed,
            schedule = { delay, task -> graph.events.schedule(Runnable(task), delay, TimeUnit.MILLISECONDS) },
            exit = { status -> exitProcess(status) },
        )
        link.publish(args.generation)
        graph.delivery.start()
        handoff.accept(socket, link::publish)
        Log.i("TsuyuServer", "Server ready uid=${Process.myUid()}")
        println("TSUYU_READY_${args.generation}")
        Looper.loop()
        socket.close()
        deadline.close()
        graph.events.shutdownNow()
    }
    private fun systemContext(): Context {
        Looper.prepareMainLooper()
        val thread = Class.forName("android.app.ActivityThread")
        val activityThread = thread.getDeclaredMethod("systemMain").invoke(null)
        return thread.getDeclaredMethod("getSystemContext").invoke(activityThread) as Context
    }
    private fun managerUid(args: ServerArgs, deadline: Deadline): Int {
        val info = deadline.call(Deadline.Use.LIFECYCLE) {
            requireNotNull(PackageManagerApis.getApplicationInfo(PACKAGE, 0, args.userId))
        }
        check(info.sourceDir == args.apkPath) { "Installed APK changed" }
        return info.uid
    }
    private fun watchPackage(args: ServerArgs, managerUid: Int, deadline: Deadline): PackageWatch {
        val snapshot = { installedPackage(args.userId) }
        val installed = deadline.call(Deadline.Use.LIFECYCLE, block = snapshot)
        val watch = PackageWatch(requireNotNull(installed), snapshot, { exitProcess(0) }, args.apkPath, managerUid)
        check(deadline.call(Deadline.Use.LIFECYCLE, block = watch::reconcile))
        return watch
    }
    private fun installedPackage(userId: Int): PackageStamp? = try {
        PackageManagerApis.getPackageInfo(PACKAGE, 0, userId)?.let { installed ->
            val application = requireNotNull(installed.applicationInfo)
            PackageStamp(application.sourceDir, installed.lastUpdateTime, application.uid)
        }
    } catch (missing: PackageManager.NameNotFoundException) { null }
}
