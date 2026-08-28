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

import android.content.Context
import android.os.Bundle
import android.platform.test.flag.junit.SetFlagsRule
import androidx.fragment.app.Fragment
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.appfunctions.CatalystConfig
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.PerScreenCatalystConfig
import com.android.settingslib.catalyst.flags.Flags
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.graph.getAppFunctionLaunchIntent
import com.android.settingslib.metadata.FixedArrayMap
import com.android.settingslib.metadata.IntroducedVersion
import com.android.settingslib.metadata.KeyParametersSchema
import com.android.settingslib.metadata.PreferenceScreenMetadata
import com.android.settingslib.metadata.PreferenceScreenMetadataFactory
import com.android.settingslib.metadata.PreferenceScreenMetadataParameterizedFactory
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyInt
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import com.android.settingslib.testutils.GraphTestUtils.setRegistryFactories
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalystV2StateProviderExecutorTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var executor: CatalystV2StateProviderExecutor
    private lateinit var originalFactories: FixedArrayMap<String, PreferenceScreenMetadataFactory>

    private val allTestScreenKeys = listOf(
        "uncategorized_screen",
        "none_screen",
        "disabled_screen",
        "bool_screen",
        "int_screen",
        "str_screen",
        "null_val_screen",
        "plain_screen",
        "passing_screen",
        "failing_screen",
        "mixed_precond_screen",
        "hint_screen",
        "fail_hint_screen",
        "item_screen",
        "multi_pref_screen",
        "param_screen",
        "int_param_screen",
        "intent_screen",
    )

    private fun createExecutor(
        vararg configs: PerScreenCatalystConfig,
    ): CatalystV2StateProviderExecutor =
        CatalystV2StateProviderExecutor(CatalystConfig(configs.toList()), context)

    private fun createExecutor(
        vararg screenKeys: String,
    ): CatalystV2StateProviderExecutor =
        CatalystV2StateProviderExecutor(
            CatalystConfig(
                screenKeys.map {
                    PerScreenCatalystConfig(enabled = true, screenKey = it)
                }
            ),
            context,
        )

    @Before
    fun setUp() {
        setFlagsRule.enableFlags(Flags.FLAG_SETTINGS_CATALYST_INFRA_UPDATE_26Q4)
        PreferenceScreenRegistry.clearForTesting()
        originalFactories = PreferenceScreenRegistry.apiPreferenceScreenFactories
        PreferenceScreenRegistry.apiContextGenerator = { _ ->
            object : ApiContext {
                override fun getString(resId: Int): String = context.getString(resId)
            }
        }
        executor = createExecutor(*allTestScreenKeys.toTypedArray())
    }

    @After
    fun tearDown() {
        PreferenceScreenRegistry.apiPreferenceScreenFactories = originalFactories
        PreferenceScreenRegistry.clearForTesting()
    }

    // ============================================================================================
    // App Function Type / Category Routing Tests
    // ============================================================================================

    @Test
    fun execute_withGetUncategorized_returnsOnlyUncategorizedScreens() = runTest {
        val uncategorizedScreen = object : PreferencesApiScreen(
            key = "uncategorized_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_system",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_system" } }
                }
            }
        }
        val batteryScreen = object : PreferencesApiScreen(
            key = "battery_screen",
            topLevelSettingsCategory = Category.BATTERY,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_BATTERY)
                preference(
                    key = "pref_battery",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_battery" } }
                }
            }
        }
        setRegistryFactories(batteryScreen, uncategorizedScreen)

        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "uncategorized_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_UNCATEGORIZED),
            ),
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "battery_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_BATTERY),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("uncategorized_screen/pref_system")
    }

    @Test
    fun execute_withGetStorage_returnsOnlyStorageScreens() = runTest {
        val storageScreen = object : PreferencesApiScreen(
            key = "storage_screen",
            topLevelSettingsCategory = Category.STORAGE,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_STORAGE)
                preference(
                    key = "pref_storage",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_storage" } }
                }
            }
        }
        val systemScreen = object : PreferencesApiScreen(
            key = "system_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {}
        setRegistryFactories(storageScreen, systemScreen)

        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "storage_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_STORAGE),
            ),
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "system_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_UNCATEGORIZED),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_STORAGE)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("storage_screen/pref_storage")
    }

    @Test
    fun execute_withGetBattery_returnsOnlyBatteryScreens() = runTest {
        val batteryScreen = object : PreferencesApiScreen(
            key = "battery_screen",
            topLevelSettingsCategory = Category.BATTERY,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_BATTERY)
                preference(
                    key = "pref_battery",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_battery" } }
                }
            }
        }
        setRegistryFactories(batteryScreen)

        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "battery_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_BATTERY),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_BATTERY)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("battery_screen/pref_battery")
    }

    @Test
    fun execute_withGetMobileData_returnsOnlyMobileDataScreens() = runTest {
        val networkScreen = object : PreferencesApiScreen(
            key = "network_screen",
            topLevelSettingsCategory = Category.NETWORK,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_MOBILE_DATA)
                preference(
                    key = "pref_network",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_network" } }
                }
            }
        }
        setRegistryFactories(networkScreen)

        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "network_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_MOBILE_DATA),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_MOBILE_DATA)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("network_screen/pref_network")
    }

    @Test
    fun execute_withGetNotifications_returnsOnlyNotificationsScreens() = runTest {
        val notifScreen = object : PreferencesApiScreen(
            key = "notif_screen",
            topLevelSettingsCategory = Category.NOTIFICATIONS,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_NOTIFICATIONS)
                preference(
                    key = "pref_notif",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_notif" } }
                }
            }
        }
        setRegistryFactories(notifScreen)

        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "notif_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_NOTIFICATIONS),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_NOTIFICATIONS)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("notif_screen/pref_notif")
    }

    @Test
    fun execute_withGetApps_returnsOnlyAppsScreens() = runTest {
        val appsScreen = object : PreferencesApiScreen(
            key = "apps_screen",
            topLevelSettingsCategory = Category.APPS,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_APPS)
                preference(
                    key = "pref_apps",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_apps" } }
                }
            }
        }
        setRegistryFactories(appsScreen)

        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "apps_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_APPS),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_APPS)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("apps_screen/pref_apps")
    }

    @Test
    fun execute_withUnconfiguredAppFunctionType_returnsEmptyStatesList() = runTest {
        val executor = createExecutor(
            PerScreenCatalystConfig(
                enabled = true,
                screenKey = "battery_screen",
                appFunctionTypes = setOf(DeviceStateAppFunctionType.GET_BATTERY),
            ),
        )

        val result = executor.execute(DeviceStateAppFunctionType.GET_METADATA)

        assertThat(result.states).isEmpty()
    }

    // ============================================================================================
    // Exclusion & Filtering Tests
    // ============================================================================================

    @Test
    fun execute_excludesAppFunctionNoneScreens() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "none_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                tags(PreferencesApiScreen.APP_FUNCTION_NONE)
                preference(
                    key = "pref_none",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).isEmpty()
    }

    @Test
    fun execute_excludesFlagDisabledScreens() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "disabled_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            override fun isFlagEnabled(context: Context): Boolean = false
            init {
                preference(
                    key = "pref_disabled",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).isEmpty()
    }

    // ============================================================================================
    // Value Formatting Tests (formatBasicValue)
    // ============================================================================================

    @Test
    fun execute_formatsBooleanPreferenceValues_trueAndFalse() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "bool_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_bool_true",
                    purpose = R.string.preference_purpose,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
                preference(
                    key = "pref_bool_false",
                    purpose = R.string.preference_purpose,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { false } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val items = result.states[0].deviceStateItems
        assertThat(items).hasSize(2)
        val trueItem = items.first { it.key == "bool_screen/pref_bool_true" }
        val falseItem = items.first { it.key == "bool_screen/pref_bool_false" }
        assertThat(trueItem.jsonValue).isEqualTo("true")
        assertThat(falseItem.jsonValue).isEqualTo("false")
    }

    @Test
    fun execute_formatsIntPreferenceValue() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "int_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_int",
                    purpose = R.string.preference_purpose,
                    type = AnyInt,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { 42 } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val item = result.states[0].deviceStateItems[0]
        assertThat(item.jsonValue).isEqualTo("42")
    }

    @Test
    fun execute_formatsStringPreferenceValue() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "str_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_str",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "test_string_value" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val item = result.states[0].deviceStateItems[0]
        assertThat(item.jsonValue).isEqualTo("test_string_value")
    }

    @Test
    fun execute_whenPreferenceValueIsNull_returnsErrorNotAllowedToRead() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "null_val_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_failing_get",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get {
                        precondition("Deny get") { Custom("Read restricted", Stability.UNSTABLE) }
                        execute { "hidden_value" }
                    }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val item = result.states[0].deviceStateItems[0]
        assertThat(item.jsonValue).isEqualTo("Error: Not allowed to read value")
    }

    // ============================================================================================
    // Screen Description & Preconditions Tests
    // ============================================================================================

    @Test
    fun execute_screenWithoutPreconditions_returnsPurposeAsDescription() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "plain_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states[0].description).isEqualTo(context.getString(R.string.preference_screen_purpose))
    }

    @Test
    fun execute_screenWithPassingAccessPreconditions_includesPassingInDescription() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "passing_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                precondition("Screen must be unlocked") { Allowed }
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val description = result.states[0].description
        assertThat(description).contains(context.getString(R.string.preference_screen_purpose))
        assertThat(description).contains("Passing screen access preconditions: Screen must be unlocked")
    }

    @Test
    fun execute_screenWithFailingAccessPreconditions_includesFailingInDescription() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "failing_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                precondition("Screen lock required") { Custom("Device is locked", Stability.UNSTABLE) }
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val description = result.states[0].description
        assertThat(description).contains("Failing screen access preconditions: Device is locked")
    }

    @Test
    fun execute_screenWithBothPassingAndFailingAccessPreconditions_includesBothInDescription() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "mixed_precond_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                precondition("Passing condition") { Allowed }
                precondition("Failing condition") { Custom("Condition not met", Stability.UNSTABLE) }
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val description = result.states[0].description
        assertThat(description).contains("Failing screen access preconditions: Condition not met")
        assertThat(description).contains("Passing screen access preconditions: Passing condition")
    }

    // ============================================================================================
    // Preference Preconditions & HintText Tests
    // ============================================================================================

    @Test
    fun execute_preferenceWithPassingPreconditions_includesPassingGetAndSetInHintText() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "hint_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                precondition("Screen precondition") { Allowed }
                preference(
                    key = "pref_with_preconds",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    precondition("Pref access precondition") { Allowed }
                    get {
                        precondition("Get precondition") { Allowed }
                        execute { "val" }
                    }
                    set {
                        precondition("Set precondition") { Allowed }
                        execute {}
                    }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val item = result.states[0].deviceStateItems[0]
        assertThat(item.hintText).contains(
            "Passing get preconditions: Screen precondition, Pref access precondition, Get precondition"
        )
        assertThat(item.hintText).contains("Passing set preconditions: Set precondition")
    }

    @Test
    fun execute_preferenceWithFailingPreconditions_includesFailingGetAndSetInHintText() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "fail_hint_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_failing_preconds",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get {
                        precondition("Get check") { Custom("Get disallowed reason", Stability.UNSTABLE) }
                        execute { "val" }
                    }
                    set {
                        precondition("Set check") { Custom("Set disallowed reason", Stability.UNSTABLE) }
                        execute {}
                    }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val item = result.states[0].deviceStateItems[0]
        assertThat(item.hintText).contains("Failing get preconditions: Get disallowed reason")
        assertThat(item.hintText).contains("Failing set preconditions: Set disallowed reason")
    }

    // ============================================================================================
    // DeviceStateItem Properties & Multi-preference Tests
    // ============================================================================================

    @Test
    fun execute_deviceStateItem_hasCorrectKeyAndPurpose() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "item_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "item_pref",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "item_value" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val item = result.states[0].deviceStateItems[0]
        assertThat(item.key).isEqualTo("item_screen/item_pref")
        assertThat(item.purpose).isEqualTo(context.getString(R.string.preference_purpose))
        assertThat(item.jsonValue).isEqualTo("item_value")
    }

    @Test
    fun execute_screenWithMultiplePreferences_returnsAllPreferenceItems() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "multi_pref_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_1" } }
                }
                preference(
                    key = "pref_2",
                    purpose = R.string.preference_purpose,
                    type = AnyInt,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { 100 } }
                }
                preference(
                    key = "pref_3",
                    purpose = R.string.preference_purpose,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val items = result.states[0].deviceStateItems
        assertThat(items).hasSize(3)
        assertThat(items.map { it.key }).containsExactly(
            "multi_pref_screen/pref_1",
            "multi_pref_screen/pref_2",
            "multi_pref_screen/pref_3"
        ).inOrder()
    }

    // ============================================================================================
    // Parameterized Screen Tests
    // ============================================================================================

    private object TestOptionEnumType : DirectFiniteOptionsType<String> {
        override val externalType = EType.String
        override fun getKey(): String = "test_option_enum"
        override fun getDescription(context: Context): String = "Test Option Enum"
        override suspend fun getOptions(
            context: Context,
            apiContext: ApiContext,
        ): List<Pair<SafetyAnnotated<String>, SafetyAnnotated<String>>> =
            listOf("user_1".safe() to "User 1".safe(), "user_2".safe() to "User 2".safe())
    }

    @Test
    fun execute_screenWithKeyParameters_expandsPerParameterValue() = runTest {
        val screenKey = "param_screen"
        val schema = KeyParametersSchema {
            parameter("userId", R.string.preference_purpose, required = true, type = TestOptionEnumType)
        }
        val screenFactory = object : PreferenceScreenMetadataParameterizedFactory {
            override val parametersSchema: KeyParametersSchema = schema

            override fun createWithKeyParameters(
                context: Context,
                keyParameters: ValidatedKeyParameters,
            ): PreferenceScreenMetadata {
                return object : PreferencesApiScreen(
                    key = screenKey,
                    topLevelSettingsCategory = Category.SYSTEM,
                    purpose = R.string.preference_screen_purpose,
                ) {
                    init {
                        this.parametersSchema = schema
                        initializeParameters(keyParameters)
                        preference(
                            key = "param_pref",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val_for_" + keyParameters.values["userId"] } }
                        }
                    }
                }
            }

            override fun keyParameters(
                context: Context,
                apiContext: ApiContext,
            ): Flow<ValidatedKeyParameters> = flowOf(
                schema.prepare("userId" to "user_1"),
                schema.prepare("userId" to "user_2"),
            )

            override fun create(context: Context, args: Bundle): PreferenceScreenMetadata =
                createWithKeyParameters(context, schema.prepare(args))

            override fun parameters(context: Context): Flow<Bundle> = emptyFlow()

            override fun create(context: Context): PreferenceScreenMetadata =
                createWithKeyParameters(context, schema.prepareEmpty())
        }

        PreferenceScreenRegistry.apiPreferenceScreenFactories =
            FixedArrayMap(1) { initializer -> initializer.put(screenKey, screenFactory) }

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).hasSize(2)

        val state1 = result.states.first { it.description.contains("userId=user_1") }
        val state2 = result.states.first { it.description.contains("userId=user_2") }

        assertThat(state1.deviceStateItems[0].jsonValue).isEqualTo("val_for_user_1")
        assertThat(state2.deviceStateItems[0].jsonValue).isEqualTo("val_for_user_2")
        assertThat(state1.intentUri).contains("itemization=user_1")
        assertThat(state2.intentUri).contains("itemization=user_2")
    }

    private object TestIntOptionEnumType : DirectFiniteOptionsType<Int> {
        override val externalType = EType.Int
        override fun getKey(): String = "test_int_option_enum"
        override fun getDescription(context: Context): String = "Test Int Option Enum"
        override suspend fun getOptions(
            context: Context,
            apiContext: ApiContext,
        ): List<Pair<SafetyAnnotated<Int>, SafetyAnnotated<String>>> =
            listOf(1.safe() to "Sub 1".safe(), 2.safe() to "Sub 2".safe())
    }

    @Test
    fun execute_screenWithIntKeyParameters_expandsPerParameterValue() = runTest {
        val screenKey = "int_param_screen"
        val schema = KeyParametersSchema {
            parameter("subId", R.string.preference_purpose, required = true, type = TestIntOptionEnumType)
        }
        val screenFactory = object : PreferenceScreenMetadataParameterizedFactory {
            override val parametersSchema: KeyParametersSchema = schema

            override fun createWithKeyParameters(
                context: Context,
                keyParameters: ValidatedKeyParameters,
            ): PreferenceScreenMetadata {
                return object : PreferencesApiScreen(
                    key = screenKey,
                    topLevelSettingsCategory = Category.SYSTEM,
                    purpose = R.string.preference_screen_purpose,
                ) {
                    init {
                        this.parametersSchema = schema
                        initializeParameters(keyParameters)
                        preference(
                            key = "int_param_pref",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val_for_" + keyParameters.values["subId"] } }
                        }
                    }
                }
            }

            override fun keyParameters(
                context: Context,
                apiContext: ApiContext,
            ): Flow<ValidatedKeyParameters> = flowOf(
                schema.prepare("subId" to "1"),
                schema.prepare("subId" to "2"),
            )

            override fun create(context: Context, args: Bundle): PreferenceScreenMetadata =
                createWithKeyParameters(context, schema.prepare(args))

            override fun parameters(context: Context): Flow<Bundle> = emptyFlow()

            override fun create(context: Context): PreferenceScreenMetadata =
                createWithKeyParameters(context, schema.prepareEmpty())
        }

        PreferenceScreenRegistry.apiPreferenceScreenFactories =
            FixedArrayMap(1) { initializer -> initializer.put(screenKey, screenFactory) }

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).hasSize(2)

        val state1 = result.states.first { it.description.contains("subId=1") }
        val state2 = result.states.first { it.description.contains("subId=2") }

        assertThat(state1.deviceStateItems).hasSize(1)
        assertThat(state2.deviceStateItems).hasSize(1)
        assertThat(state1.deviceStateItems[0].jsonValue).isEqualTo("val_for_1")
        assertThat(state2.deviceStateItems[0].jsonValue).isEqualTo("val_for_2")
        assertThat(state1.intentUri).contains("itemization=1")
        assertThat(state2.intentUri).contains("itemization=2")
    }

    // ============================================================================================
    // Launch Intent URI Tests
    // ============================================================================================

    @Test
    fun execute_returnsValidLaunchIntentUri() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "intent_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val" } }
                }
            }
        }
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        val expectedIntent = getAppFunctionLaunchIntent("intent_screen", null)
        assertThat(result.states[0].intentUri).isEqualTo(expectedIntent)
    }

    @Test
    fun execute_whenNoScreensMatch_returnsEmptyStatesList() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "battery_screen",
            topLevelSettingsCategory = Category.BATTERY,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {}
        setRegistryFactories(screen)

        val result = executor.execute(DeviceStateAppFunctionType.GET_STORAGE)

        assertThat(result.states).isEmpty()
    }

    // ============================================================================================
    // Screen Skipping Tests (shouldSkipScreen)
    // ============================================================================================

    @Test
    fun execute_screenWithoutPreconditionsAndWithoutPreferences_isSkipped() = runTest {
        val emptyScreen = object : PreferencesApiScreen(
            key = "empty_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {}
        setRegistryFactories(emptyScreen)

        val executor = createExecutor("empty_screen")
        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).isEmpty()
    }

    @Test
    fun execute_screenWithPreconditionsAndWithoutPreferences_isNotSkipped() = runTest {
        val precondOnlyScreen = object : PreferencesApiScreen(
            key = "precond_only_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                precondition("Screen precondition") { Allowed }
            }
        }
        setRegistryFactories(precondOnlyScreen)

        val executor = createExecutor("precond_only_screen")
        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems).isEmpty()
        assertThat(result.states[0].description).contains("Passing screen access preconditions: Screen precondition")
    }

    @Test
    fun execute_screenWithoutPreconditionsAndWithPreferences_isNotSkipped() = runTest {
        val prefOnlyScreen = object : PreferencesApiScreen(
            key = "pref_only_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref_1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_1" } }
                }
            }
        }
        setRegistryFactories(prefOnlyScreen)

        val executor = createExecutor("pref_only_screen")
        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems).hasSize(1)
        assertThat(result.states[0].deviceStateItems[0].key).isEqualTo("pref_only_screen/pref_1")
    }

    @Test
    fun execute_screenWithPreconditionsAndWithPreferences_isNotSkipped() = runTest {
        val precondAndPrefScreen = object : PreferencesApiScreen(
            key = "precond_and_pref_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                precondition("Screen precondition") { Allowed }
                preference(
                    key = "pref_1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "val_1" } }
                }
            }
        }
        setRegistryFactories(precondAndPrefScreen)

        val executor = createExecutor("precond_and_pref_screen")
        val result = executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)

        assertThat(result.states).hasSize(1)
        assertThat(result.states[0].deviceStateItems).hasSize(1)
        assertThat(result.states[0].description).contains("Passing screen access preconditions: Screen precondition")
    }

    // ============================================================================================
    // AppListRepository Caching Tests
    // ============================================================================================

    @Test
    fun execute_enablesAndDisablesAppListRepositoryCaching_duringExecution() = runTest {
        var cachingDuringExecution = false
        val screen = object : PreferencesApiScreen(
            key = "caching_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get {
                        execute {
                            cachingDuringExecution = AppListRepositoryImpl.useCaching
                            "val"
                        }
                    }
                }
            }
        }
        setRegistryFactories(screen)

        val executor = createExecutor("caching_screen")
        assertThat(AppListRepositoryImpl.useCaching).isFalse()
        executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)
        assertThat(cachingDuringExecution).isTrue()
        assertThat(AppListRepositoryImpl.useCaching).isFalse()
    }

    @Test
    fun execute_whenExceptionOccurs_resetsAppListRepositoryCaching() = runTest {
        val screen = object : PreferencesApiScreen(
            key = "caching_fail_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
            init {
                preference(
                    key = "pref1",
                    purpose = R.string.preference_purpose,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get {
                        execute {
                            throw RuntimeException("Simulated error")
                        }
                    }
                }
            }
        }
        setRegistryFactories(screen)

        val executor = createExecutor("caching_fail_screen")
        assertThat(AppListRepositoryImpl.useCaching).isFalse()
        try {
            executor.execute(DeviceStateAppFunctionType.GET_UNCATEGORIZED)
        } catch (ignored: Exception) {
        }
        assertThat(AppListRepositoryImpl.useCaching).isFalse()
    }
}
