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

package com.android.settings.notification

import android.app.Flags.nmOldNasMigrationCleanup
import android.os.UserManager
import android.provider.Settings.Secure
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledForUser
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

@ProvidePreferenceScreen(ConfigureNotificationSettingsApiScreen.KEY)
class ConfigureNotificationSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        fragment = ConfigureNotificationSettings::class,
        purpose = R.string.configure_notification_settings_purpose,
    ) {
    internal var notificationBackend = NotificationBackend()

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        // Hide silent notification in status bar
        preference(
            key = "prf_silent_icons_enabled",
            purpose = R.string.silent_icons_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { !android.app.Flags.statusBarSettings() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.silent_icons_toggle_precondition) {
                val userManager = context.getSystemService(UserManager::class.java)
                if (userManager?.isGuestUser == true) {
                    DisabledForUser(R.string.silent_icons_toggle_unsupported_guest_user)
                } else {
                    Allowed
                }
            }

            get { execute { notificationBackend.shouldHideSilentStatusBarIcons(context) } }

            set { execute { value -> notificationBackend.setHideSilentStatusIcons(value) } }
        }

        // Allow notification snoozing
        preference(
            key = "prf_show_snooze_options_enabled",
            purpose = R.string.show_snooze_options_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    Secure.getInt(context.contentResolver, Secure.SHOW_NOTIFICATION_SNOOZE, 0) == 1
                }
            }

            set {
                execute { value ->
                    Secure.putInt(
                        context.contentResolver,
                        Secure.SHOW_NOTIFICATION_SNOOZE,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        // Notification dot on app icon
        preference(
            key = "prf_notification_badging_enabled",
            purpose = R.string.notification_badging_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.notification_badging_precondition) {
                val supported =
                    context.resources.getBoolean(
                        com.android.internal.R.bool.config_notificationBadging
                    )
                if (supported) Allowed
                else DisabledByDeviceConfiguration(R.string.notification_badging_unsupported)
            }

            get {
                execute {
                    Secure.getInt(context.contentResolver, Secure.NOTIFICATION_BADGING, 1) == 1
                }
            }

            set {
                execute { value ->
                    Secure.putInt(
                        context.contentResolver,
                        Secure.NOTIFICATION_BADGING,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        // Enhanced notifications (NAS)
        preference(
            key = "prf_notification_assistant_enabled",
            purpose = R.string.notification_assistant_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { !android.app.Flags.nmContextualDisplayLaunch() }

            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)

            precondition(R.string.notification_assistant_precondition) {
                val defaultNAS = notificationBackend.defaultNotificationAssistant
                if (defaultNAS != null) Allowed
                else DisabledByDeviceConfiguration(R.string.notification_assistant_unsupported)
            }

            get {
                execute {
                    val defaultNas = notificationBackend.defaultNotificationAssistant
                    val allowedNas = notificationBackend.allowedNotificationAssistant
                    allowedNas != null && allowedNas == defaultNas
                }
            }

            set {
                execute { value ->
                    val defaultNAS = notificationBackend.defaultNotificationAssistant
                    val cn = if (value) defaultNAS else null
                    if (!nmOldNasMigrationCleanup()) {
                        val userId = context.userId
                        if (
                            Secure.getIntForUser(
                                context.contentResolver,
                                Secure.NAS_SETTINGS_UPDATED,
                                0,
                                userId,
                            ) == 0
                        ) {
                            notificationBackend.setNASMigrationDoneAndResetDefault(
                                userId,
                                cn != null,
                            )
                        }
                    }
                    notificationBackend.setNotificationAssistantGranted(cn)
                }
            }
        }
    }

    companion object {
        const val KEY = "configure_notification_settings"
    }
}
