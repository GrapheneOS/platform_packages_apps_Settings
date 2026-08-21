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

package com.android.settings.notification.app

import android.app.ActivityManager
import android.app.NotificationManager.BUBBLE_PREFERENCE_ALL
import android.app.NotificationManager.BUBBLE_PREFERENCE_NONE
import android.app.NotificationManager.BUBBLE_PREFERENCE_SELECTED
import android.content.Context
import android.content.pm.PackageManager
import com.android.settings.R
import com.android.settings.applications.AppInfoBase.ARG_PACKAGE_NAME
import com.android.settings.applications.InstalledPackageName
import com.android.settings.flags.Flags
import com.android.settings.notification.BubbleHelper
import com.android.settings.notification.BubbleNotificationSettingsApiScreen
import com.android.settings.notification.NotificationBackend
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes

// LINT.IfChange
@ProvidePreferenceScreen(AppBubbleNotificationSettingsApiScreen.KEY, parameterized = true)
class AppBubbleNotificationSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        fragment = AppBubbleNotificationSettings::class,
        purpose = R.string.notification_bubbles_app_purpose,
    ) {
    internal var notificationBackend = NotificationBackend()

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        parameters {
            parameter(
                name = ARG_PACKAGE_NAME,
                purpose = R.string.app_parameter_purpose,
                required = true,
                type = InstalledPackageName,
            )

            prepareScreenExtras { extras ->
                extras.putString(ARG_PACKAGE_NAME, parameters[ARG_PACKAGE_NAME])
            }
        }

        preference(
            key = PREFERENCE_KEY,
            purpose = R.string.notification_bubbles_app_preference_purpose,
            type =
                CustomEnum(
                    enumClass = BubbleOption::class,
                    description = R.string.notification_bubbles_app_preference_description,
                ),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            precondition("The device must support Bubbles.") {
                if (BubbleHelper.isSupportedByDevice(context)) {
                    Allowed
                } else {
                    val am = context.getSystemService(ActivityManager::class.java)
                    if (am.isLowRamDevice) {
                        HardwareUnsupported("Low ram devices do not support Bubbles.")
                    } else {
                        HardwareUnsupported("The device does not support Bubbles.")
                    }
                }
            }
            precondition("Bubbles need to be enabled on the device.") {
                if (BubbleHelper.isEnabledUserWide(context)) {
                    Allowed
                } else {
                    InvalidPreference(
                        otherPreferenceScreenKey = BubbleNotificationSettingsApiScreen.KEY,
                        otherPreferenceKey = BubbleNotificationSettingsApiScreen.PREFERENCE_KEY,
                        otherPreferenceParams = parameters,
                        "Bubbles need to be enabled on the device.",
                    )
                }
            }
            get {
                execute {
                    val appData = getAppData(context, parameters)
                    val preference =
                        notificationBackend.getBubblePreference(appData.pkg, appData.uid)
                    BubbleOption.entries.find { it.asApiValue == preference } ?: BubbleOption.NONE
                }
            }
            set {
                execute { value ->
                    val appData = getAppData(context, parameters)
                    notificationBackend.setAllowBubbles(appData.pkg, appData.uid, value.asApiValue)
                }
            }
        }
    }

    data class AppData(val pkg: String, val uid: Int)

    private fun getAppData(context: Context, parameters: ValidatedKeyParameters): AppData {
        val packageName = parameters.getRequired(ARG_PACKAGE_NAME)
        val uid =
            context.packageManager.getPackageUid(packageName, PackageManager.PackageInfoFlags.of(0))
        return AppData(packageName, uid)
    }

    enum class BubbleOption(override val asApiValue: Int, override val purpose: Int) :
        EnumApiWithRes<Int> {
        NONE(BUBBLE_PREFERENCE_NONE, R.string.bubble_app_setting_none),
        ALL(BUBBLE_PREFERENCE_ALL, R.string.bubble_app_setting_all),
        SELECTED(BUBBLE_PREFERENCE_SELECTED, R.string.bubble_app_setting_selected),
    }

    companion object {
        const val KEY = "app_bubble_notification_settings"
        const val PREFERENCE_KEY = "prf_app_bubble_notification"
    }
}
// LINT.ThenChange(AppBubbleNotificationSettings.java, BubblePreferenceController.java)
