/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

internal inline fun <reified VM : ViewModel> ComponentActivity.activityViewModel(crossinline create: () -> VM): VM =
    ViewModelProvider(this, viewModelFactory { initializer { create() } })[VM::class.java]

internal inline fun <reified VM : ViewModel> ComponentActivity.tsuyuViewModel(crossinline create: (TsuyuGraph) -> VM): VM =
    activityViewModel { create(TsuyuGraph.get(application)) }

internal fun <T> ComponentActivity.performEvents(events: Flow<T>, perform: (T) -> Unit) {
    lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { events.collect { perform(it) } } }
}
