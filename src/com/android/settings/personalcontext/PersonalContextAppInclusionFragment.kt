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

import android.app.settings.SettingsEnums
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment

class PersonalContextAppInclusionFragment : DashboardFragment() {

    private var showSystem = false

    override fun onCreate(icicle: Bundle?) {
        super.onCreate(icicle)
        showSystem = icicle?.getBoolean(EXTRA_SHOW_SYSTEM) ?: false
        use(PersonalContextAppListPreferenceController::class.java).setShowSystem(showSystem)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.add(
            Menu.NONE,
            MENU_SHOW_SYSTEM,
            Menu.NONE,
            if (showSystem) R.string.menu_hide_system else R.string.menu_show_system,
        )
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == MENU_SHOW_SYSTEM) {
            showSystem = !showSystem
            item.setTitle(if (showSystem) R.string.menu_hide_system else R.string.menu_show_system)
            use(PersonalContextAppListPreferenceController::class.java)
                .setShowSystem(showSystem)
                .rebuild()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(EXTRA_SHOW_SYSTEM, showSystem)
    }

    override fun getLogTag(): String = TAG

    override fun getMetricsCategory(): Int = SettingsEnums.PERSONAL_CONTEXT_APP_INCLUSION

    override fun getPreferenceScreenResId(): Int = R.xml.personal_context_app_inclusion

    companion object {
        private const val TAG = "PersonalContextAppInclusion"
        private const val MENU_SHOW_SYSTEM = Menu.FIRST
        private const val EXTRA_SHOW_SYSTEM = "show_system"
    }
}
