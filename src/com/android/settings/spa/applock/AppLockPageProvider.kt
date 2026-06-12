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

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.android.settings.R
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spaprivileged.template.app.AppListPage

/**
 * [SettingsPageProvider] for the App Lock settings page.
 *
 * Provides navigation details, the entry preference, and the page composition for the App Lock
 * applications list in the SPA architecture.
 */
// TODO(b/509863013): Unify authentication flow for the whole app lock settings experience.
object AppLockPageProvider : SettingsPageProvider {
    override val name = "AppLockList"

    @Composable
    override fun Page(arguments: Bundle?) {
        AppLockListPage()
    }
}

/**
 * Main Composable function for the App Lock Settings page. Renders the [AppListPage] component with
 * the [AppLockListModel] for the full user only, as App Lock does not support work profiles.
 */
@Composable
fun AppLockListPage() {
    val context = LocalContext.current
    val listModel = remember(context) { AppLockListModel(context) }
    // TODO(b/509863013): If device becomes insecure, go back to the AppLockFragment, which will
    //  display a warning.
    AppListPage(
        title = stringResource(R.string.app_lock_page_title),
        listModel = listModel,
        supportProfiles = false,
        noMoreOptions = true,
        customAppInfoFlags = PackageManager.GET_APP_LOCK_INFO,
    )
}
