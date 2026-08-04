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

package com.android.settings.datausage

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.android.settings.R
import com.android.settings.applications.AppInfoBase
import com.android.settings.applications.InstalledPackageName
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settings.widget.FooterPreferenceBinding
import com.android.settings.widget.FooterPreferenceMetadata
import com.android.settings.wifi.repository.DataUsageRepository
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceTitleProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.ApiPreference
import com.android.settingslib.metadata.preferencesapi.GetConfig
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.multiusers.ManagementScope.OWN_USER
import com.android.settingslib.metadata.preferencesapi.multiusers.PreferenceTarget.USER
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.Precondition
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * The [PreferencesApiScreen] for the App Data Usage screen.
 *
 * This screen allows users to view and manage mobile data usage for a specific app.
 */
@ProvidePreferenceScreen(AppDataUsageScreenApi.KEY, parameterized = true)
class AppDataUsageScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.APPS,
        fragment = AppDataUsage::class,
        purpose = R.string.app_data_usage_screen_purpose,
        alreadyPartiallyMigrated = DataUsageAppDetailScreen::class,
    ) {

    private val repository = featureFactory.wifiFeatureProvider.dataUsageRepository

    private fun getPackageName(): String? = keyParameters?.get(KEY_APP_PACKAGE_NAME)

    init {
        flag { Flags.catalystMigration26q2() }

        parameters {
            parameter(
                name = KEY_APP_PACKAGE_NAME,
                purpose = R.string.app_data_usage_parameter_purpose,
                type = InstalledPackageName,
                required = true,
            )

            prepareScreenExtras { extras ->
                val packageName: String =
                    parameters[KEY_APP_PACKAGE_NAME] ?: return@prepareScreenExtras
                extras.putString(KEY_APP_PACKAGE_NAME, packageName)

                val uid: Int = runBlocking(Dispatchers.IO) { repository.getPackageUid(packageName) }
                extras.putInt(AppInfoBase.ARG_PACKAGE_UID, uid)
            }
        }

        preference(
            key = KEY_APP_BACKGROUND_DATA_SWITCH,
            purpose = R.string.app_background_data_switch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            get {
                execute {
                    val packageName = getPackageName() ?: return@execute false
                    repository.isImmutableBackgroundAndDataSaver(packageName) ||
                        !repository.isPolicyReject(packageName)
                }
            }
            set {
                precondition(R.string.app_background_data_switch_purpose) {
                    val packageName = parameters.getRequired(KEY_APP_PACKAGE_NAME)
                    if (repository.isImmutableBackgroundAndDataSaver(packageName)) {
                        Custom(
                            R.string.app_background_data_switch_purpose,
                            stability = PreconditionStability.UNSTABLE,
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value: Boolean ->
                    val packageName = getPackageName() ?: return@execute
                    repository.setPolicyReject(packageName, !value)
                }
            }
        }

        preference(
            key = KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH,
            purpose = R.string.app_unrestricted_mobile_data_usage_switch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            precondition(R.string.app_unrestricted_mobile_data_usage_switch_preconditions) {
                val packageName = parameters.getRequired(KEY_APP_PACKAGE_NAME)

                runBlocking(Dispatchers.IO) {
                    if (repository.isPolicyAllowAvailable(packageName)) {
                        Allowed
                    } else {
                        Log.w(TAG, "Unrestricted Mobile Data is unavailable for $packageName")

                        // TODO(b/474027987) Catalyst: migrate the Disallowed to InvalidPreference
                        Custom(
                            R.string.app_unrestricted_mobile_data_usage_switch_unavailable,
                            stability = PreconditionStability.UNSTABLE,
                        )
                    }
                }
            }
            get {
                execute {
                    val packageName = getPackageName() ?: return@execute false
                    repository.isImmutableBackgroundAndDataSaver(packageName) ||
                        repository.isPolicyAllow(packageName)
                }
            }
            set {
                precondition(R.string.app_unrestricted_mobile_data_usage_switch_purpose) {
                    val packageName = parameters.getRequired(KEY_APP_PACKAGE_NAME)
                    if (repository.isImmutableBackgroundAndDataSaver(packageName)) {
                        Custom(
                            R.string.unrestricted_app_summary,
                            stability = PreconditionStability.UNSTABLE,
                        )
                    } else {
                        Allowed
                    }
                }
                execute { value: Boolean ->
                    val packageName = getPackageName() ?: return@execute
                    repository.setPolicyAllow(packageName, value)
                }
            }
        }

        preferences.add(ExemptFooterPreference(repository, this))
    }

    companion object {
        private const val TAG = "AppDataUsageScreenApi"
        const val KEY = "api_app_data_usage_screen"
        const val KEY_APP_PACKAGE_NAME = "app"
        const val KEY_APP_BACKGROUND_DATA_SWITCH = "prf_app_background_data_enabled"
        const val KEY_APP_UNRESTRICTED_MOBILE_DATA_USAGE_SWITCH =
            "prf_app_unrestricted_mobile_data_enabled"
        const val METADATA_IMMUTABLE_BACKGROUND_DATA_SAVER_STRING =
            "com.android.settings.datausage.IMMUTABLE_BACKGROUND_DATA_SAVER_STRING"

        @JvmStatic
        fun getAppProvidedString(context: Context, packageName: String): String? {
            try {
                val appInfo =
                    context.packageManager.getApplicationInfo(
                        packageName,
                        PackageManager.GET_META_DATA,
                    )
                val resId =
                    appInfo?.metaData?.getInt(METADATA_IMMUTABLE_BACKGROUND_DATA_SAVER_STRING) ?: 0
                if (resId != 0) {
                    val res = context.packageManager.getResourcesForApplication(packageName)
                    return res.getString(resId)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load exempt string for $packageName", e)
            }
            return null
        }
    }
}

private class ExemptFooterPreference(
    private val repository: DataUsageRepository,
    private val screen: AppDataUsageScreenApi,
) :
    ApiPreference<String, String>(flagConfig = null, appliesTo = USER(canManage = OWN_USER)),
    FooterPreferenceMetadata,
    FooterPreferenceBinding,
    PreferenceAvailabilityProvider,
    PreferenceTitleProvider {

    override val purpose: Int = R.string.app_data_usage_screen_purpose
    override val key: String = "prf_immutable_background_data_saver_footer"
    override val type = AnyString
    override val valueType: Class<String> = String::class.java
    override val supportsWrite: Boolean = false

    override val getScreenParameters = { screen.keyParameters }
    override val getParametersSchema = { screen.keyParametersSchema }
    override val getParameters = { screen.keyParameters }

    override val screenPermissions = null
    override val screenPreconditions = emptyList<Precondition>()
    override val permissions = null
    override val preconditions = emptyList<Precondition>()

    override val get =
        GetConfig<String>(permissions = null, preconditions = emptyList(), execute = { "" })
    override val set = null

    private fun getPackageName(): String? =
        screen.keyParameters?.get(AppDataUsageScreenApi.KEY_APP_PACKAGE_NAME)

    override fun isAvailable(context: Context): Boolean {
        val packageName = getPackageName() ?: return false
        return repository.isImmutableBackgroundAndDataSaver(packageName) &&
            getTitle(context) != null
    }

    override val availabilityDescription: String = "Immutable background and data saver footer"

    override fun getAvailabilityStability(): PreconditionStability = PreconditionStability.UNSTABLE

    override fun getTitle(context: Context): CharSequence? {
        val packageName = getPackageName() ?: return null
        return AppDataUsageScreenApi.getAppProvidedString(context, packageName)
    }
}
