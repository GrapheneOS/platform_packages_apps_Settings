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

package com.android.settings.appfunctions.executors

import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.getSettingsCatalystConfig
import com.android.settings.display.darkmode.DarkModeScreenOnAccessibility
import com.android.settings.display.darkmode.DarkModeScreen
import com.android.settings.localepicker.AppLocalePickerApiFirstScreen
import com.android.settings.notification.StatusBarSettingsNotificationApiScreen
import com.android.settings.notification.StatusBarSettingsSystemApiScreen
import com.android.settings.notification.app.ConversationListScreen
import com.android.settings.spa.app.catalyst.AppInfoScreenApiFirst
import com.android.settings.supervision.applimits.view.SupervisionAppLimitEditorScreen
import com.android.settings.supervision.applimits.view.SupervisionManageAllAppsScreen
import com.android.settings.wifi.details2.WifiPrivacyScreenApi
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalystStateProviderConfigTest {

    @Test
    fun getSettingsCatalystConfig_containsAddedScreens() {
        val config = getSettingsCatalystConfig()
        val configsMap = config.screenConfigs.associateBy { it.screenKey }

        // 1. DarkModeScreenOnAccessibility (disabled)
        val darkModeAccessibility = configsMap[DarkModeScreenOnAccessibility.KEY]
        assertThat(darkModeAccessibility).isNotNull()
        assertThat(darkModeAccessibility!!.enabled).isFalse()

        // 2. StatusBarSettingsSystemApiScreen (enabled)
        val statusBarSystem = configsMap[StatusBarSettingsSystemApiScreen.KEY]
        assertThat(statusBarSystem).isNotNull()
        assertThat(statusBarSystem!!.enabled).isTrue()

        // 3. SupervisionAppLimitEditorScreen (enabled)
        val supervisionAppLimit = configsMap[SupervisionAppLimitEditorScreen.KEY]
        assertThat(supervisionAppLimit).isNotNull()
        assertThat(supervisionAppLimit!!.enabled).isTrue()

        // 4. AppInfoScreenApiFirst (enabled, GET_APPS)
//        val appInfo = configsMap[AppInfoScreenApiFirst.KEY]
//        assertThat(appInfo).isNotNull()
//        assertThat(appInfo!!.enabled).isTrue()
//        assertThat(appInfo.appFunctionTypes).containsExactly(DeviceStateAppFunctionType.GET_APPS)

//        // 5. AppLocalePickerApiFirstScreen (enabled, GET_APPS)
//        val appLocale = configsMap[AppLocalePickerApiFirstScreen.KEY]
//        assertThat(appLocale).isNotNull()
//        assertThat(appLocale!!.enabled).isTrue()
//        assertThat(appLocale.appFunctionTypes).containsExactly(DeviceStateAppFunctionType.GET_APPS)

        // 6. SupervisionManageAllAppsScreen (enabled, GET_APPS)
        val supervisionManageAllApps = configsMap[SupervisionManageAllAppsScreen.KEY]
        assertThat(supervisionManageAllApps).isNotNull()
        assertThat(supervisionManageAllApps!!.enabled).isTrue()
        assertThat(supervisionManageAllApps.appFunctionTypes).containsExactly(DeviceStateAppFunctionType.GET_APPS)

        // 7. ConversationListScreen (enabled)
        val conversationList = configsMap[ConversationListScreen.KEY]
        assertThat(conversationList).isNotNull()
        assertThat(conversationList!!.enabled).isTrue()

        // 8. WifiPrivacyScreenApi (enabled, GET_MOBILE_DATA)
        val wifiPrivacy = configsMap[WifiPrivacyScreenApi.KEY]
        assertThat(wifiPrivacy).isNotNull()
        assertThat(wifiPrivacy!!.enabled).isTrue()
        assertThat(wifiPrivacy.appFunctionTypes).containsExactly(DeviceStateAppFunctionType.GET_MOBILE_DATA)

        // 9. StatusBarSettingsNotificationApiScreen (enabled, GET_NOTIFICATIONS)
        val statusBarNotification = configsMap[StatusBarSettingsNotificationApiScreen.KEY]
        assertThat(statusBarNotification).isNotNull()
        assertThat(statusBarNotification!!.enabled).isTrue()
        assertThat(statusBarNotification.appFunctionTypes).containsExactly(DeviceStateAppFunctionType.GET_NOTIFICATIONS)
    }
}
