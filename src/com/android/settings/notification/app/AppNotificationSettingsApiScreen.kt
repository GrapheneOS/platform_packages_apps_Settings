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

import android.Manifest.permission.PACKAGE_USAGE_STATS
import android.Manifest.permission.STATUS_BAR_SERVICE
import android.content.Context
import android.content.pm.PackageManager
import android.icu.text.RelativeDateTimeFormatter
import android.os.Bundle
import com.android.settings.R
import com.android.settings.applications.AppInfoBase.ARG_PACKAGE_NAME
import com.android.settings.applications.InstalledPackageName
import com.android.settings.applications.PackageParameterizedScreenFactory
import com.android.settings.flags.Flags
import com.android.settings.notification.NotificationBackend
import com.android.settings.notification.NotificationInternalApi
import com.android.settings.notification.asNotification
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.KeyParametersSchema
import com.android.settingslib.metadata.ParameterizedPreferenceScreenArgumentsFactory
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.utils.StringUtil
import kotlinx.coroutines.flow.Flow

@OptIn(NotificationInternalApi::class)
@ProvidePreferenceScreen(AppNotificationSettingsApiScreen.KEY, parameterized = true)
class AppNotificationSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        fragment = AppNotificationSettings::class,
        purpose = R.string.app_notifications_screen_purpose,
    ) {
    internal var backend = NotificationBackend()

    init {
        flag { Flags.catalystMigration26q2() }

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
            key = "prf_allow_app_notification_enabled",
            purpose = R.string.app_notifications_allow,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            permissions(STATUS_BAR_SERVICE) // SystemUI-only, but not enforced for agents.

            get {
                execute {
                    val appData = getAppData(context, parameters)
                    !backend.getNotificationsBanned(appData.pkg, appData.uid)
                }
            }

            set {
                execute { value ->
                    val appData = getAppData(context, parameters)
                    backend.setNotificationsEnabledForPackage(appData.pkg, appData.uid, value)
                }
            }
        }

        preference(
            key = "prf_notification_dot_enabled",
            purpose = R.string.app_notifications_dot,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.notification_badging_precondition) {
                val supported =
                    context.resources.getBoolean(
                        com.android.internal.R.bool.config_notificationBadging
                    )
                if (supported) {
                    Allowed
                } else {
                    DisabledByDeviceConfiguration(R.string.notification_badging_unsupported)
                }
            }

            get {
                execute {
                    val appData = getAppData(context, parameters)
                    backend.canShowBadge(appData.pkg, appData.uid)
                }
            }

            set {
                execute { value ->
                    val appData = getAppData(context, parameters)
                    backend.setShowBadge(appData.pkg, appData.uid, value)
                }
            }
        }

        preference(
            key = "prf_last_notification_time",
            purpose = R.string.app_last_notification_time_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            flag { Flags.catalystMigration26q4() }

            get {
                permissions(PACKAGE_USAGE_STATS)
                precondition(R.string.app_last_notification_time_purpose) {
                    val appData = getAppData(context, parameters)
                    val lastNotificationTimes =
                        apiContext.asNotification().lastNotificationTimes.get()
                    val hasNotifications = lastNotificationTimes.containsKey(appData.pkg)
                    if (hasNotifications) {
                        Allowed
                    } else {
                        Custom(
                            R.string.app_last_notification_time_purpose,
                            stability = Stability.UNSTABLE,
                        )
                    }
                }

                execute {
                    val appData = getAppData(context, parameters)
                    val lastNotificationTimes =
                        apiContext.asNotification().lastNotificationTimes.get()
                    val lastNotificationTimeMs = lastNotificationTimes[appData.pkg] ?: 0L
                    if (lastNotificationTimeMs == 0L) {
                        ""
                    } else {
                        val nowMs = System.currentTimeMillis()
                        val lastNotificationTimeAgoMs = nowMs - lastNotificationTimeMs
                        StringUtil.formatRelativeTime(
                                context,
                                lastNotificationTimeAgoMs.toDouble(),
                                true, // withSeconds
                                RelativeDateTimeFormatter.Style.LONG,
                            )
                            .toString()
                    }
                }
            }
        }
    }

    data class AppData(val pkg: String, val uid: Int)

    fun getAppData(context: Context, parameters: ValidatedKeyParameters): AppData {
        val packageName = parameters.getRequired(ARG_PACKAGE_NAME)
        val uid =
            context.packageManager.getPackageUid(packageName, PackageManager.PackageInfoFlags.of(0))
        return AppData(packageName, uid)
    }

    companion object : ParameterizedPreferenceScreenArgumentsFactory {
        const val KEY = "app_notifications"

        private val delegate = PackageParameterizedScreenFactory(ARG_PACKAGE_NAME)

        override val parametersSchema: KeyParametersSchema
            get() = delegate.parametersSchema

        @JvmStatic
        override fun keyParameters(context: Context): Flow<ValidatedKeyParameters> =
            delegate.keyParameters(context)

        @Deprecated(
            "This method will be removed once the catalyst framework stops passing the arguments as a bundle. Use keyParameters instead."
        )
        @JvmStatic
        fun parameters(context: Context): Flow<Bundle> = delegate.parameters(context)
    }
}
