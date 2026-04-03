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

package com.android.settings.supervision.applimits.view

import android.app.Application
import android.app.settings.SettingsEnums
import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import com.android.settings.R
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepositoryImpl
import com.android.settings.supervision.applimits.viewmodel.SupervisionAppLimitsViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import com.android.settingslib.widget.UntitledPreferenceCategoryMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Screen for managing all apps on the device. (Settings > Parental controls > App limits). */
@ProvidePreferenceScreen(SupervisionManageAllAppsScreen.KEY)
open class SupervisionManageAllAppsScreen : PreferenceScreenMixin, PreferenceLifecycleProvider {

    private lateinit var viewModel: SupervisionAppLimitsViewModel

    override val key: String = KEY

    override val purpose: Int
        get() = R.string.supervision_manage_all_apps_purpose

    override val title: Int
        get() = R.string.supervision_manage_all_apps_title

    override val icon: Int
        get() = R.drawable.ic_hourglass_empty

    override val highlightMenuKey: Int
        get() = R.string.menu_key_supervision

    override fun getMetricsCategory() = SettingsEnums.SUPERVISION_MANAGE_ALL_APPS

    open fun createRepository(context: Context): SupervisionAppLimitsRepository =
        SupervisionAppLimitsRepositoryImpl(context)

    override fun onCreate(context: PreferenceLifecycleContext) {
        if (isContainer(context)) {
            val appLimitsRepository = createRepository(context)
            val application = context.applicationContext as Application
            val factory = SupervisionAppLimitsViewModel.Factory(appLimitsRepository)
            val viewModelStoreOwner = context.lifecycleOwner as ViewModelStoreOwner
            viewModel =
                ViewModelProvider(viewModelStoreOwner, factory)[
                    SupervisionAppLimitsViewModel::class.java]

            val preferenceGroup = context.findPreference<PreferenceGroup>(INSTALLED_APPS_GROUP)
            preferenceGroup?.let { group ->
                context.lifecycleScope.launch {
                    viewModel.installedApps.collect { apps ->
                        group.removeAll()
                        apps.forEach { app ->
                            val pref =
                                Preference(context).apply {
                                    title = app.appName
                                    icon = app.icon
                                }
                            group.addPreference(pref)
                        }
                    }
                }
            }
        }
    }

    override fun getPreferenceHierarchy(context: Context, coroutineScope: CoroutineScope) =
        preferenceHierarchy(context) {
            +UntitledPreferenceCategoryMetadata(
                INSTALLED_APPS_GROUP,
                R.string.supervision_manage_all_apps_purpose,
            ) order 0
        }

    companion object {
        const val KEY = "supervision_manage_all_apps"
        internal const val INSTALLED_APPS_GROUP = "installed_apps_group"
    }
}
