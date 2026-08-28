/*
 * Copyright (C) 2025 The Android Open Source Project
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

import android.app.AppInteractionManager
import android.app.OnAppInteractionAccessChangedListener
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settings.R
import com.android.settings.appinteraction.AppInteractionAccessUtil
import com.android.settings.appinteraction.AppInteractionManagerWrapperImpl
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spaprivileged.model.app.userHandle
import com.android.settingslib.utils.StringUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest

@Composable
fun ManageAgentAppInteractionAccessPreference(app: ApplicationInfo) {
    val context = LocalContext.current
    val userContext =
        remember(context, app.userHandle) { context.createContextAsUser(app.userHandle, 0) }
    val wrapper = remember(userContext) { AppInteractionManagerWrapperImpl(userContext) }
    val allowedCountFlow =
        remember(app.packageName, userContext, wrapper) {
                if (!AppInteractionAccessUtil.isAppInteractionAccessEnabled(userContext)) {
                    flowOf(null)
                } else {
                    val appInteractionManager =
                        checkNotNull(
                            userContext.getSystemService(AppInteractionManager::class.java)
                        ) {
                            "AppInteractionManager service must exist when feature flag is enabled."
                        }
                    callbackFlow {
                            val listener = OnAppInteractionAccessChangedListener { uid ->
                                if (uid == app.uid) {
                                    trySend(Unit)
                                }
                            }
                            appInteractionManager.addAccessChangedListener(
                                userContext.mainExecutor,
                                listener,
                            )
                            trySend(Unit)
                            awaitClose {
                                appInteractionManager.removeAccessChangedListener(listener)
                            }
                        }
                        .mapLatest { wrapper.getAllowedTargetAppsCount(app.packageName) }
                        .flowOn(Dispatchers.Default)
                }
            }
            .collectAsStateWithLifecycle(initialValue = null)

    val allowedCount = allowedCountFlow.value
    if (allowedCount == null) return

    val summary =
        StringUtil.getIcuPluralsString(
            context,
            allowedCount,
            R.string.manage_agent_app_interaction_access_settings_summary,
        )
    Preference(
        object : PreferenceModel {
            override val title =
                stringResource(R.string.manage_agent_app_interaction_access_settings_title)
            override val summary = { summary }
            override val onClick = { startManageAppInteractionAccessActivity(context, app) }
        }
    )
}

private fun startManageAppInteractionAccessActivity(context: Context, app: ApplicationInfo) {
    val intent =
        Intent(AppInteractionManager.ACTION_MANAGE_INTERACTOR_ACCESS)
            .putExtra(AppInteractionManager.EXTRA_INTERACTOR_PACKAGE_NAME, app.packageName)
    context.startActivityAsUser(intent, app.userHandle)
}
