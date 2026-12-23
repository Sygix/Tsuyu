/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.language

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.activityViewModel
import fr.sygix.tsuyu.ui.theme.*
import kotlinx.coroutines.launch

abstract class LocalizedActivity : ComponentActivity() {
    protected lateinit var languageModel: LanguageViewModel
    private var localized: Context? = null

    override fun getResources(): Resources = localized?.resources ?: super.getResources()

    protected open fun languageGateway(): AppLanguageGateway = AndroidAppLanguageGateway(applicationContext)
    protected open val gatesUncertainLanguage = true
    protected open fun onLanguageGateBack() { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        languageModel = activityViewModel { LanguageViewModel(languageGateway()) }
        lifecycleScope.launch {
            var applied: LanguageState? = null
            languageModel.ui.collect { ui ->
                val state = ui.language ?: return@collect
                val previous = applied
                if (previous != null) {
                    if (previous != state && !isFinishing) recreate()
                    return@collect
                }
                val config = Configuration(baseContext.resources.configuration)
                config.setLocales(LocaleList.forLanguageTags(state.effective.tag))
                localized = baseContext.createConfigurationContext(config)
                applied = state
            }
        }
        languageModel.refresh()
    }

    override fun onResume() {
        super.onResume()
        languageModel.refresh()
    }

    protected fun setLocalizedContent(content: @Composable () -> Unit) {
        setContent {
            val ui = languageModel.ui.collectAsStateWithLifecycle().value
            val state = ui.language
            if (state == null || ui.uncertain && gatesUncertainLanguage) {
                LanguageStartup(ui, languageModel::refresh, ::onLanguageGateBack)
            } else {
                val context = remember(state, LocalConfiguration.current) {
                    val config = Configuration(baseContext.resources.configuration)
                    config.setLocales(LocaleList.forLanguageTags(state.effective.tag))
                    baseContext.createConfigurationContext(config)
                }
                CompositionLocalProvider(LocalActivity provides this, LocalContext provides context,
                    LocalConfiguration provides context.resources.configuration,
                    LocalResources provides context.resources) { content() }
            }
        }
    }
}

@Composable
internal fun LanguageStartup(ui: LanguageUi, retry: () -> Unit, back: () -> Unit) {
    val focus = remember { FocusRequester() }
    BackHandler(onBack = back)
    TsuyuTheme {
        Box(
            Modifier.fillMaxSize().background(TsuyuColors.background)
                .padding(horizontal = TsuyuSpacing.safeHorizontal, vertical = TsuyuSpacing.safeVertical),
            Alignment.Center,
        ) {
            if (ui.error) {
                ScreenMessage(
                    stringResource(R.string.app_name),
                    message = stringResource(if (ui.uncertain) R.string.language_uncertain else R.string.language_error),
                ) { ActionButton(stringResource(R.string.retry), retry, Modifier.focusRequester(focus)) }
            } else ScreenMessage(stringResource(R.string.app_name), visual = { LoadingVisual() })
        }
        LaunchedEffect(ui.error) { if (ui.error) focus.requestFocus(FocusDirection.Enter) }
    }
}
