/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.spa.app.appinfo

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settings.R
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spa.widget.ui.Footer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

private const val TAG = "RegisteredAppStoreInfoPreference"

@Composable
fun RegisteredAppStoreInfoPreference(app: ApplicationInfo) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val presenter =
        remember(app.packageName) { RegisteredAppStoreInfoPresenter(context, app, coroutineScope) }
    val summaryText = stringResource(R.string.ras_store_details_summary)
    val enabled by presenter.enabledFlow.collectAsStateWithLifecycle(initialValue = false)
    Preference(
        object : PreferenceModel {
            override val title = stringResource(R.string.ras_store_details_title)
            override val summary = { summaryText }
            override val enabled = { enabled }
            override val onClick = presenter::startActivity
        }
    )
}

private class RegisteredAppStoreInfoPresenter(
    private val context: Context,
    private val app: ApplicationInfo,
    private val coroutineScope: CoroutineScope,
) {
    private val storeInfoFlow =
        flow {
                val storeInfo =
                    try {
                        val packageInfo =
                            context.packageManager.getPackageInfo(
                                app.packageName,
                                PackageManager.PackageInfoFlags.of(
                                    PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                                ),
                            )
                        context.packageManager.packageInstaller.getRegisteredAppStoreInfo(
                            packageInfo
                        )
                    } catch (e: Exception) {
                        Log.e(
                            TAG,
                            "Failed to get registered app store info for ${app.packageName}",
                            e,
                        )
                        null
                    }
                emit(storeInfo)
            }
            .shareIn(coroutineScope + Dispatchers.IO, SharingStarted.WhileSubscribed(), 1)

    val enabledFlow = storeInfoFlow.map { it?.developerUri != null }

    fun startActivity() {
        coroutineScope.launch {
            val storeInfo = storeInfoFlow.firstOrNull()
            val websiteUri = storeInfo?.developerUri
            if (websiteUri != null) {
                val intent = Intent(Intent.ACTION_VIEW, websiteUri)
                try {
                    context.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    Log.e(TAG, "No activity found to handle web intent for ${app.packageName}", e)
                }
            }
        }
    }
}

@Composable
fun RegisteredAppStoreFooter() {
    val helpUrl = stringResource(com.android.internal.R.string.config_registeredAppStoreHelpUrl)
    val descriptionText = stringResource(R.string.ras_store_description_text)
    val learnMoreText = stringResource(R.string.ras_store_learn_more_text)
    val linkStyles =
        TextLinkStyles(
            style =
                SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                )
        )
    Footer {
        val annotatedString = buildAnnotatedString {
            append(descriptionText)
            if (helpUrl.isNotBlank()) {
                append("\n\n")
                pushLink(LinkAnnotation.Url(url = helpUrl, styles = linkStyles))
                append(learnMoreText)
                pop()
            }
        }
        Text(
            text = annotatedString,
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
        )
    }
}
