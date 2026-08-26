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

package com.android.settings.personalcontext

import android.app.Application
import android.content.Context
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.applications.AppUtils
import com.android.settingslib.applications.ApplicationsState
import com.android.settingslib.applications.ApplicationsState.AppEntry
import com.android.settingslib.core.lifecycle.LifecycleObserver
import com.android.settingslib.core.lifecycle.events.OnDestroy
import com.android.settingslib.core.lifecycle.events.OnPause
import com.android.settingslib.core.lifecycle.events.OnResume
import com.android.settingslib.widget.AppSwitchPreference
import java.util.ArrayList

class PersonalContextAppListPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key),
    ApplicationsState.Callbacks,
    LifecycleObserver,
    OnResume,
    OnPause,
    OnDestroy {

    private val applicationsState =
        ApplicationsState.getInstance(context.applicationContext as Application)
    private val session = applicationsState.newSession(this, null)
    private var category: PreferenceCategory? = null
    var showSystem: Boolean = false
        private set

    fun setShowSystem(showSystem: Boolean): PersonalContextAppListPreferenceController {
        this.showSystem = showSystem
        return this
    }

    fun rebuild() {
        val filter =
            if (showSystem) {
                ApplicationsState.FILTER_DOWNLOADED_AND_LAUNCHER_NOT_QUIET
            } else {
                ApplicationsState.CompoundFilter(
                    ApplicationsState.FILTER_THIRD_PARTY,
                    ApplicationsState.FILTER_DOWNLOADED_AND_LAUNCHER_NOT_QUIET,
                )
            }
        session.rebuild(filter, ApplicationsState.ALPHA_COMPARATOR)
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        category = screen.findPreference(preferenceKey)
    }

    override fun onResume() {
        session.onResume()
        rebuild()
    }

    override fun onPause() {
        session.onPause()
    }

    override fun onDestroy() {
        session.onDestroy()
    }

    override fun onRunningStateChanged(running: Boolean) {}

    override fun onPackageListChanged() {
        rebuild()
    }

    override fun onRebuildComplete(apps: ArrayList<AppEntry>?) {
        val currentCategory = category ?: return
        if (apps == null) {
            currentCategory.removeAll()
            return
        }

        currentCategory.removeAll()

        for (entry in apps) {
            val appPref = AppSwitchPreference(mContext)
            appPref.key = entry.info.packageName
            appPref.title = entry.label
            appPref.icon = AppUtils.getIcon(mContext, entry)
            appPref.isPersistent = false

            val appController =
                PersonalContextAppPreferenceController(mContext, entry.info.packageName)
            appPref.isChecked = appController.isPersonalContextForAppEnabled()

            appPref.setOnPreferenceChangeListener { _, newValue ->
                val checked = newValue as Boolean
                appController.setPersonalContextEnabled(checked)
                true
            }

            currentCategory.addPreference(appPref)
        }
    }

    override fun onPackageIconChanged() {}

    override fun onPackageSizeChanged(packageName: String) {}

    override fun onAllSizesComputed() {}

    override fun onLauncherInfoChanged() {}

    override fun onLoadEntriesCompleted() {
        rebuild()
    }
}
