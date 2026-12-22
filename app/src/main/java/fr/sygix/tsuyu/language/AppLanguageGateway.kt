/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.language

import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

interface AppLanguageGateway {
    suspend fun current(): LanguageState
    suspend fun select(language: AppLanguage?)
}

class AndroidAppLanguageGateway(
    context: Context,
    private val store: LanguageStorage = LanguageStore(context),
) : AppLanguageGateway {
    private val platform = if (Build.VERSION.SDK_INT >= 33) PlatformLanguage(context) else null
    private val mutex = Mutex()

    override suspend fun current(): LanguageState = exclusively {
        val selected = if (platform == null) store.read().selected else platform.selected()
        val locales = platform?.system() ?: Resources.getSystem().configuration.locales
        LanguageState(selected, AppLanguage.resolve(List(locales.size()) { locales[it] }))
    }

    override suspend fun select(language: AppLanguage?) = exclusively {
        if (platform == null) store.select(language) else platform.select(language)
    }

    private suspend fun <T> exclusively(operation: suspend () -> T): T = withContext(Dispatchers.IO) {
        withTimeout(5_000) {
            mutex.withLock {
                migrate()
                operation()
            }
        }
    }

    private suspend fun migrate() {
        if (platform == null) return
        val saved = try { store.read() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            Log.e("Tsuyu", "Legacy language preference unreadable; migration skipped", failure)
            return
        }
        if (saved.migrated) return
        if (platform.empty() && saved.selected != null) platform.select(saved.selected)
        try { store.migrated() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { Log.e("Tsuyu", "Language migration not recorded; it will be retried", failure) }
    }
}

@android.annotation.TargetApi(33)
private class PlatformLanguage(context: Context) {
    private val manager = requireNotNull(context.getSystemService(android.app.LocaleManager::class.java))
    suspend fun empty() = barrier.read { manager.applicationLocales.isEmpty }
    suspend fun selected() = barrier.read { manager.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.let(AppLanguage::of) }
    suspend fun system(): LocaleList = barrier.read { manager.systemLocales }
    suspend fun select(language: AppLanguage?) = barrier.write {
        manager.applicationLocales = language?.let { LocaleList.forLanguageTags(it.tag) }
            ?: LocaleList.getEmptyLocaleList()
    }
    companion object { private val barrier = LanguageWriteBarrier() }
}
