/*
 * Copyright (C) 2024 The Android Open Source Project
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
import android.content.pm.ApplicationInfo
import android.icu.text.ListFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.android.settings.R
import com.android.settings.appinteraction.AppInteractionAccessUtil
import com.android.settings.utils.HsuUtils
import com.android.settingslib.applications.PermissionsSummaryHelper
import com.android.settingslib.spa.framework.util.formatString
import com.android.settingslib.spaprivileged.framework.common.asUser
import com.android.settingslib.spaprivileged.model.app.permissionsChangedFlow
import com.android.settingslib.spaprivileged.model.app.userHandle
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.suspendCancellableCoroutine

data class AppPermissionSummaryState(val summary: String, val enabled: Boolean)

@Composable
fun rememberAppPermissionSummary(app: ApplicationInfo): Flow<AppPermissionSummaryState> {
    val context = LocalContext.current
    return remember(app) { AppPermissionSummaryRepository(context, app).flow }
}

class AppPermissionSummaryRepository(
    private val context: Context,
    private val app: ApplicationInfo,
) {
    private val userContext = context.asUser(app.userHandle)

    val flow =
        merge(context.permissionsChangedFlow(app), appInteractionAccessChangedFlow())
            .mapLatest { getPermissionSummary() }
            .flowOn(Dispatchers.Default)

    private fun appInteractionAccessChangedFlow(): Flow<Unit> {
        if (!AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)) {
            return emptyFlow()
        }
        val appInteractionManager =
            checkNotNull(context.getSystemService(AppInteractionManager::class.java)) {
                "AppInteractionManager service must exist when feature flag is enabled."
            }

        return callbackFlow {
            val listener = OnAppInteractionAccessChangedListener { uid ->
                if (uid == app.uid) {
                    trySend(Unit)
                }
            }
            appInteractionManager.addAccessChangedListener(context.mainExecutor, listener)
            trySend(Unit)
            awaitClose { appInteractionManager.removeAccessChangedListener(listener) }
        }
    }

    private suspend fun getPermissionSummary() = suspendCancellableCoroutine { continuation ->
        // Skip permission summary for HSU apps.
        if (HsuUtils.isHsuApp(context, app)) {
            continuation.resume(AppPermissionSummaryState(summary = "", enabled = true))
            return@suspendCancellableCoroutine
        }

        PermissionsSummaryHelper.getPermissionSummary(userContext, app.packageName) {
            requestedPermissionCount: Int,
            additionalGrantedPermissionCount: Int,
            grantedGroupLabels: List<CharSequence> ->
            val summaryState =
                if (requestedPermissionCount == 0) {
                    noPermissionRequestedState()
                } else {
                    val labels =
                        getDisplayLabels(additionalGrantedPermissionCount, grantedGroupLabels)
                    val summary =
                        if (labels.isNotEmpty()) {
                            ListFormatter.getInstance().format(labels)
                        } else {
                            context.getString(
                                R.string.runtime_permissions_summary_no_permissions_granted
                            )
                        }
                    AppPermissionSummaryState(summary = summary, enabled = true)
                }
            continuation.resume(summaryState)
        }
    }

    private fun noPermissionRequestedState() =
        AppPermissionSummaryState(
            summary =
                context.getString(R.string.runtime_permissions_summary_no_permissions_requested),
            enabled = false,
        )

    private fun getDisplayLabels(
        additionalGrantedPermissionCount: Int,
        grantedGroupLabels: List<CharSequence>,
    ): List<CharSequence> =
        if (additionalGrantedPermissionCount == 0) {
            grantedGroupLabels
        } else {
            grantedGroupLabels +
                // N additional permissions.
                context.formatString(
                    R.string.runtime_permissions_additional_count,
                    "count" to additionalGrantedPermissionCount,
                )
        }
}
