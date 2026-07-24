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

package com.android.settings.applications.intentpicker

import android.Manifest.permission.UPDATE_DOMAIN_VERIFICATION_USER_SELECTION
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.os.UserHandle
import android.util.Log
import com.android.settings.R
import com.android.settings.applications.AppInfoBase.ARG_PACKAGE_NAME
import com.android.settings.applications.InstalledPackageName
import com.android.settings.flags.Flags
import com.android.settingslib.applications.AppUtils
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes

// LINT.IfChange
@ProvidePreferenceScreen(AppLaunchApiScreen.KEY, parameterized = true)
class AppLaunchApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.APPS,
        fragment = AppLaunchSettings::class,
        purpose = R.string.app_launch_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }

        tags(APP_FUNCTION_APPS)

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

        precondition(R.string.app_launch_settings_screen_preconditions) {
            val packageName = parameters.getRequired(ARG_PACKAGE_NAME)
            val packageInfo =
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.MATCH_DISABLED_COMPONENTS.toLong() or
                            PackageManager.MATCH_ANY_USER.toLong() or
                            PackageManager.GET_SIGNING_CERTIFICATES.toLong() or
                            PackageManager.GET_PERMISSIONS.toLong() or
                            PackageManager.MATCH_ARCHIVED_PACKAGES
                    ),
                )
            val appInfo = packageInfo.applicationInfo
            when {
                appInfo == null -> {
                    Custom(
                        R.string.app_launch_screen_app_unavailable,
                        stability = PreconditionStability.UNSTABLE,
                    )
                }
                appInfo.flags and ApplicationInfo.FLAG_INSTALLED == 0 -> {
                    Custom(
                        R.string.app_launch_screen_app_not_installed,
                        stability = PreconditionStability.UNSTABLE,
                    )
                }
                !appInfo.enabled -> {
                    Custom(
                        R.string.app_launch_screen_app_disabled,
                        stability = PreconditionStability.UNSTABLE,
                    )
                }
                AppUtils.isInstant(appInfo) -> {
                    // Technically unstable but unlikely to change.
                    Custom(
                        R.string.app_launch_screen_app_instant,
                        stability = PreconditionStability.UNSTABLE,
                    )
                }
                AppUtils.isBrowserApp(context, packageName, UserHandle.myUserId()) -> {
                    // Technically unstable but unlikely to change.
                    Custom(
                        R.string.app_launch_screen_app_browser,
                        stability = PreconditionStability.UNSTABLE,
                    )
                }
                else -> Allowed
            }
        }

        preference(
            key = RADIO_PREFERENCE_KEY,
            purpose = R.string.app_launch_mode_selector_purpose,
            type =
                CustomEnum(
                    AppLaunchMode::class,
                    R.string.app_launch_mode_selector_customenum_description,
                ),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.app_launch_preference_preconditions) {
                val packageName = parameters.getRequired(ARG_PACKAGE_NAME)
                val domainVerificationManager =
                    context.getSystemService(DomainVerificationManager::class.java)
                val userState =
                    IntentPickerUtils.getDomainVerificationUserState(
                        domainVerificationManager,
                        packageName,
                    )
                if (userState != null) {
                    Allowed
                } else {
                    Custom(
                        R.string.app_launch_preference_disabled,
                        stability = PreconditionStability.UNSTABLE,
                    )
                }
            }

            get {
                execute {
                    val packageName = parameters.getRequired(ARG_PACKAGE_NAME)
                    val domainVerificationManager =
                        context.getSystemService(DomainVerificationManager::class.java)
                    val userState =
                        IntentPickerUtils.getDomainVerificationUserState(
                            domainVerificationManager,
                            packageName,
                        )
                    if (userState?.isLinkHandlingAllowed == true) {
                        AppLaunchMode.OPEN_IN_APP
                    } else {
                        AppLaunchMode.OPEN_IN_BROWSER
                    }
                }
            }

            set {
                permissions(UPDATE_DOMAIN_VERIFICATION_USER_SELECTION)
                execute { value ->
                    val packageName = parameters.getRequired(ARG_PACKAGE_NAME)
                    val domainVerificationManager =
                        context.getSystemService(DomainVerificationManager::class.java)
                    val allowed = value == AppLaunchMode.OPEN_IN_APP
                    try {
                        domainVerificationManager?.setDomainVerificationLinkHandlingAllowed(
                            packageName,
                            allowed,
                        )
                    } catch (e: PackageManager.NameNotFoundException) {
                        Log.w(TAG, "setRadioPreference: ${e.message}")
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "AppLaunchApiScreen"
        const val KEY = "launch_by_default"
        internal const val RADIO_PREFERENCE_KEY = "prf_app_launch_mode_selector"
        internal const val OPEN_IN_APP_VALUE = 0
        internal const val OPEN_IN_BROWSER_VALUE = 1
    }
}

// LINT.ThenChange(AppLaunchSettings.java, ../appinfo/AppOpenByDefaultPreferenceController.java)

internal enum class AppLaunchMode(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    OPEN_IN_APP(AppLaunchApiScreen.OPEN_IN_APP_VALUE, R.string.app_launch_open_in_app),
    OPEN_IN_BROWSER(AppLaunchApiScreen.OPEN_IN_BROWSER_VALUE, R.string.app_launch_open_in_browser),
}
