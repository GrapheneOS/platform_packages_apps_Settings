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

package com.android.settings.spa.applock

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.compose.runtime.Composable
import com.android.internal.app.AppLockActivity
import com.android.internal.app.AppLockPermissionReviewActivity
import com.android.settings.R
import com.android.settings.safetycenter.ui.applock.AppLockResultHelper
import com.android.settings.spa.applock.SpinnerItem.Companion.toSpinnerItem
import com.android.settings.spa.livedata.observeAsCallback
import com.android.settingslib.spa.widget.ui.SpinnerOption
import com.android.settingslib.spaprivileged.model.app.AppEntry
import com.android.settingslib.spaprivileged.model.app.AppListModel
import com.android.settingslib.spaprivileged.model.app.AppRecord
import com.android.settingslib.spaprivileged.template.app.AppListItemModel
import com.android.settingslib.spaprivileged.template.app.AppListSwitchItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Model representing an application record in the App Lock settings page.
 *
 * @property isAppLockEnabledInitially The initial App Lock enabled state of the application when
 *   the record was created. This stable snapshot is used for sorting and grouping to prevent the
 *   list items from immediately shifting or changing groups while the user is actively interacting
 *   with the toggles. This property is refreshed by the [AppLockListModel.filter] method only when
 *   the sorting option changes to [SpinnerItem.LockedAtTop] to ensure correct re-sorting and
 *   grouping.
 */
data class AppLockRecord(
    override val app: ApplicationInfo,
    val label: String,
    val controller: AppLockController,
    val lastTimeUsed: Long,
    val isAppLockEnabledInitially: Boolean = app.isAppLockEnabled,
) : AppRecord

/**
 * Implementation of [AppListModel] for the App Lock settings page.
 *
 * It handles the data flow transformation (loading, filtering supported apps, creating
 * controllers), sorting options (by lock status, recency, or alphabetical), grouping, and the
 * rendering of list items using [AppListSwitchItem].
 *
 * @param launchAppPermissionReview Callback invoked to launch the App Lock permission review flow.
 *   The callback receives the [AppLockRecord] of the app pending App Lock enablement, and the
 *   `reviewType` identifying the type of review required.
 */
class AppLockListModel(
    private val context: Context,
    private val repository: AppLockRepository = AppLockRepository(context),
    private val launchAppPermissionReview: (record: AppLockRecord, reviewType: Int) -> Unit,
) : AppListModel<AppLockRecord> {

    /**
     * Transforms the input flows of userId and application list into a flow of [AppLockRecord]s.
     * Filters out applications that neither support App Lock nor currently have App Lock enabled.
     *
     * Apps that currently have App Lock enabled are included even if they are no longer supported
     * (e.g. apps that become headless or OEM-exempt after a system update) to ensure users always
     * have a way to disable App Lock for them. Once disabled, they will not be displayed on
     * subsequent visits.
     *
     * We combine the recent apps flow with [appListFlow] to ensure the list is reloaded when the
     * framework triggers a reload (e.g. on package change events).
     *
     * Note: We do not combine App Lock state change events here to keep the list stable and avoid
     * immediate re-sorting when switches are toggled. Individual item updates are handled by the
     * controller updating the LiveData directly and modifying the ApplicationInfo state in-place.
     */
    override fun transform(
        userIdFlow: Flow<Int>,
        appListFlow: Flow<List<ApplicationInfo>>,
    ): Flow<List<AppLockRecord>> =
        repository.getRecentAppsFlow(userIdFlow).combine(appListFlow) { recentApps, appList ->
            appList.mapNotNull { app ->
                if (app.isAppLockSupported || app.isAppLockEnabled) {
                    val label = app.loadLabel(context.packageManager).toString()
                    AppLockRecord(
                        app = app,
                        label = label,
                        controller = AppLockController(repository, app),
                        lastTimeUsed = recentApps[app.packageName] ?: 0L,
                    )
                } else {
                    null
                }
            }
        }

    /**
     * Re-evaluates the App Lock record list whenever the user changes the spinner sorting option.
     *
     * If the selected option is [SpinnerItem.LockedAtTop], we map the records to capture a new
     * stable snapshot of [isAppLockEnabledInitially] using the current in-place
     * [ApplicationInfo.isAppLockEnabled] state. This is necessary because "Locked at top" is the
     * only option that sorts and groups based on this specific value, and we need to refresh it
     * when this option is selected. For other sorting options, we return the record list flow
     * unmodified as they do not depend on [isAppLockEnabledInitially].
     */
    override fun filter(
        userIdFlow: Flow<Int>,
        option: Int,
        recordListFlow: Flow<List<AppLockRecord>>,
    ): Flow<List<AppLockRecord>> {
        if (option.toSpinnerItem() != SpinnerItem.LockedAtTop) {
            return recordListFlow
        }
        return recordListFlow.map { recordList ->
            recordList.map { record ->
                if (record.isAppLockEnabledInitially != record.app.isAppLockEnabled) {
                    record.copy(isAppLockEnabledInitially = record.app.isAppLockEnabled)
                } else {
                    record
                }
            }
        }
    }

    override fun getSpinnerOptions(recordList: List<AppLockRecord>): List<SpinnerOption> {
        return SpinnerItem.entries.map { item ->
            SpinnerOption(id = item.ordinal, text = context.getString(item.stringResId))
        }
    }

    override fun getComparator(option: Int) =
        when (option.toSpinnerItem()) {
            SpinnerItem.LockedAtTop -> compareByDescending { it.record.isAppLockEnabledInitially }

            SpinnerItem.Recent -> compareByDescending { it.record.lastTimeUsed }

            SpinnerItem.All -> compareBy<AppEntry<AppLockRecord>> { 0 }
        }.then(super.getComparator(option))

    override fun getGroupTitle(option: Int, record: AppLockRecord): String? {
        if (option.toSpinnerItem() == SpinnerItem.LockedAtTop) {
            return if (record.isAppLockEnabledInitially) {
                context.getString(R.string.app_lock_locked_header)
            } else {
                context.getString(R.string.app_lock_not_locked_header)
            }
        }
        return null
    }

    /**
     * Composable function that defines how an individual App Lock item is rendered in the list.
     * Renders a switch that enables or disables App Lock for the app.
     */
    @Composable
    override fun AppListItemModel<AppLockRecord>.AppItem() {
        AppListSwitchItem(
            checked = record.controller.isEnabled.observeAsCallback(),
            changeable = { true },
            onCheckedChange = { checked ->
                if (checked) {
                    val reviewType =
                        AppLockActivity.getPermissionReviewType(context, record.app.packageName)
                    if (reviewType != AppLockPermissionReviewActivity.REVIEW_TYPE_INVALID) {
                        launchAppPermissionReview(record, reviewType)
                    } else {
                        val success = record.controller.setEnabled(enabled = true)
                        if (!success) {
                            AppLockResultHelper.showEnablementFailureToast(context, label)
                        }
                    }
                } else {
                    val success = record.controller.setEnabled(false)
                    if (!success) {
                        // A failed disablement of App Lock is not reported, as this state is
                        // considered impossible and indicates an implementation error.
                        Log.w(TAG, "Failed to disable App Lock for ${record.app.packageName}, which"
                                + " should not be possible.")
                    }
                }
            },
        )
    }

    companion object {
        private const val TAG = "AppLockListModel"
    }
}

enum class SpinnerItem(val stringResId: Int) {
    LockedAtTop(R.string.app_lock_sort_locked_at_top),
    Recent(R.string.app_lock_sort_recent),
    All(R.string.app_lock_sort_all);

    companion object {
        fun Int.toSpinnerItem(): SpinnerItem = entries[this]
    }
}
