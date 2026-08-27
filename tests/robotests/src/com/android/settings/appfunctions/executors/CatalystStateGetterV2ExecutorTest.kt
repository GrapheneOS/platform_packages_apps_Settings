/*
 * Copyright 2026 The Android Open Source Project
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

import android.app.Application
import android.app.appsearch.GenericDocument
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateItemProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateItemsProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateScreensProviderExecutorResult
import com.android.settings.applications.InstalledPackageName
import com.android.settingslib.catalyst.flags.Flags
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.FixedArrayMap
import com.android.settingslib.metadata.IntroducedVersion
import com.android.settingslib.metadata.PreferenceScreenMetadata
import com.android.settingslib.metadata.PreferenceScreenMetadataFactory
import com.android.settingslib.metadata.PreferenceScreenMetadataParameterizedFactory
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalystStateGetterV2ExecutorTest {

    @get:Rule
    val setFlagsRule = SetFlagsRule()

    private lateinit var executor: CatalystStateGetterV2Executor
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun setUp() {
        setFlagsRule.enableFlags(Flags.FLAG_SETTINGS_CATALYST_INFRA_UPDATE_26Q4)

        PreferenceScreenRegistry.clearForTesting()
        PreferenceScreenRegistry.apiPreferenceScreenFactories = FixedArrayMap()
        PreferenceScreenRegistry.uiPreferenceScreenFactories = FixedArrayMap()
        PreferenceScreenRegistry.apiContextGenerator = { _ ->
            object : ApiContext {
                override fun getString(resId: Int): String = "fake_string"
            }
        }

        executor = CatalystStateGetterV2Executor(context)
    }

    @After
    fun tearDown() {
        PreferenceScreenRegistry.clearForTesting()
    }

    @Test
    fun execute_nullParams_throwsException() = runTest {
        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    executor.execute(
                        DeviceStateAppFunctionType.GET_DEVICE_STATE,
                        null
                    )
                }
            }
        assertThat(exception.message).isEqualTo("Provided params are null.")
    }

    @Test
    fun execute_getDeviceState_returnsPreferenceValue() = runTest {
        val screenKey = "test_screen"
        val prefKey = "test_pref_bool"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createGetDeviceStateParams(prefKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo(prefKey)
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("true")
    }

    @Test
    fun execute_getDeviceState_itemized_returnsPreferenceValue() = runTest {
        val screenKey = "test_screen_itemized"
        val prefKey = "test_pref_itemized"

        setupParameterizedScreen(screenKey = screenKey, prefKey = prefKey)

        val params = createGetDeviceStateParams(prefKey, listOf("com.android.chrome"))
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key)
            .isEqualTo("$prefKey:itemized[\"com.android.chrome\"]")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("com.android.chrome")
    }

    @Test
    fun execute_getDeviceState_slashFormattedKey_returnsPreferenceValue() = runTest {
        val screenKey = "test_screen_slash"
        val prefKey = "test_pref_slash"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        registerScreens(screen)

        val fullKey = "$screenKey/$prefKey"
        val params = createGetDeviceStateParams(fullKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo(fullKey)
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("true")
    }

    @Test
    fun execute_getDeviceState_slashFormattedKey_itemized_returnsPreferenceValue() = runTest {
        val screenKey = "test_screen_slash_itemized"
        val prefKey = "test_pref_slash_itemized"

        setupParameterizedScreen(screenKey = screenKey, prefKey = prefKey)

        val fullKey = "$screenKey/$prefKey"
        val params = createGetDeviceStateParams(fullKey, listOf("com.android.chrome"))
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key)
            .isEqualTo("$fullKey:itemized[\"com.android.chrome\"]")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("com.android.chrome")
    }

    @Test
    fun execute_getDeviceState_invalidKey_returnsError() = runTest {
        val params = createGetDeviceStateParams("nonexistent_pref")
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE, params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo("nonexistent_pref")
        assertThat(result.result?.deviceStateItem?.purpose).isEqualTo("N/A")
        assertThat(result.result?.deviceStateItem?.jsonValue)
            .isEqualTo("Error: Preference key not found")
    }

    @Test
    fun execute_getDeviceState_failingPrecondition_returnsError() = runTest {
        val screenKey = "test_screen_precondition"
        val prefKey = "test_pref_failing_precondition"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    precondition("Test access precondition failure") {
                        Custom("Access precondition failure", Stability.UNSTABLE)
                    }
                    get { execute { true } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createGetDeviceStateParams(prefKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo(prefKey)
        assertThat(result.result?.deviceStateItem?.jsonValue)
            .isEqualTo("Error: Access precondition failure")
    }

    @Test
    fun execute_getDeviceState_failingScreenPrecondition_returnsError() = runTest {
        val screenKey = "test_screen_failing_screen_precondition"
        val prefKey = "test_pref_on_failing_screen"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                precondition("Test screen access precondition failure") {
                    Custom("Screen access precondition failure", Stability.UNSTABLE)
                }
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createGetDeviceStateParams(prefKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo(prefKey)
        assertThat(result.result?.deviceStateItem?.jsonValue)
            .isEqualTo("Error: Screen access precondition failure")
    }

    @Test
    fun execute_getDeviceState_readError_returnsError() = runTest {
        val screenKey = "test_screen_read_error"
        val prefKey = "test_pref_read_error"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { error("Read error") } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createGetDeviceStateParams(prefKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo(prefKey)
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("Error: Invalid value")
    }

    @Test
    fun execute_getDeviceState_screenWithAppFunctionNone_returnsError() = runTest {
        val screenKey = "test_screen_app_function_none"
        val prefKey = "test_pref_none"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                tags(APP_FUNCTION_NONE)
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createGetDeviceStateParams(prefKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE,
            params
        ) as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo(prefKey)
        assertThat(result.result?.deviceStateItem?.purpose).isEqualTo("N/A")
        assertThat(result.result?.deviceStateItem?.jsonValue)
            .isEqualTo("Error: Preference key not found")
    }

    @Test
    fun execute_getDeviceStateItems_returnsMultiplePreferenceValues() = runTest {
        val screenKey = "test_screen"
        val prefBoolKey = "test_pref_bool"
        val prefStringKey = "test_pref_string"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefBoolKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { false } }
                }
                preference(
                    key = prefStringKey,
                    purpose = 1,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { "hello_v2" } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefBoolKey, screenKey)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefStringKey, screenKey)

        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(prefBoolKey),
            createGetDeviceStateItemDoc(prefStringKey),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS, params
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(2)
        val item1 = result.items.find { it.key == prefBoolKey }
        assertThat(item1?.jsonValue).isEqualTo("false")
        val item2 = result.items.find { it.key == prefStringKey }
        assertThat(item2?.jsonValue).isEqualTo("hello_v2")
    }

    @Test
    fun execute_getDeviceStateItems_itemized_returnsMultiplePreferenceValues() = runTest {
        val screenKey = "test_screen_itemized_batch"
        val prefKey = "test_pref_itemized_batch"

        setupParameterizedScreen(screenKey = screenKey, prefKey = prefKey)

        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(prefKey, listOf("com.android.chrome"), id = "id1"),
            createGetDeviceStateItemDoc(prefKey, listOf("com.android.youtube"), id = "id2"),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
            params
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(2)
        val item1 = result.items.find { it.key == "$prefKey:itemized[\"com.android.chrome\"]" }
        assertThat(item1?.jsonValue).isEqualTo("com.android.chrome")
        val item2 = result.items.find { it.key == "$prefKey:itemized[\"com.android.youtube\"]" }
        assertThat(item2?.jsonValue).isEqualTo("com.android.youtube")
    }

    @Test
    fun execute_getDeviceStateItems_slashFormattedKey_returnsPreferenceValue() = runTest {
        val screenKey = "test_screen_slash_items"
        val prefKey = "test_pref_slash_items"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        registerScreens(screen)

        val fullKey = "$screenKey/$prefKey"
        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(fullKey),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
            params
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(1)
        assertThat(result.items.first().key).isEqualTo(fullKey)
        assertThat(result.items.first().jsonValue).isEqualTo("true")
    }

    @Test
    fun execute_getDeviceStateItems_invalidKey_returnsError() = runTest {
        val screenKey = "test_screen"
        val prefBoolKey = "test_pref_bool"
        val nonexistentKey = "nonexistent_pref"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefBoolKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { false } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefBoolKey, screenKey)

        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(prefBoolKey),
            createGetDeviceStateItemDoc(nonexistentKey),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
            params
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(2)
        val item1 = result.items.find { it.key == prefBoolKey }
        assertThat(item1?.jsonValue).isEqualTo("false")
        val item2 = result.items.find { it.key == nonexistentKey }
        assertThat(item2?.purpose).isEqualTo("N/A")
        assertThat(item2?.jsonValue).isEqualTo("Error: Preference key not found")
    }

    @Test
    fun execute_getDeviceStateItems_failingPrecondition_returnsError() = runTest {
        val screenKey = "test_screen_preconditions"
        val prefAllowedKey = "test_pref_allowed"
        val prefDisallowedKey = "test_pref_disallowed"

        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefAllowedKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    precondition("Allowed precondition") { Allowed }
                    get { execute { true } }
                }
                preference(
                    key = prefDisallowedKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    precondition("Disallowed precondition") {
                        Custom("Disallowed reason", Stability.UNSTABLE)
                    }
                    get { execute { false } }
                }
            }
        }
        registerScreens(screen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefAllowedKey, screenKey)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefDisallowedKey, screenKey)

        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(prefAllowedKey),
            createGetDeviceStateItemDoc(prefDisallowedKey),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
            params
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(2)
        val allowedItem = result.items.find { it.key == prefAllowedKey }
        assertThat(allowedItem?.jsonValue).isEqualTo("true")
        val disallowedItem = result.items.find { it.key == prefDisallowedKey }
        assertThat(disallowedItem?.jsonValue).isEqualTo("Error: Disallowed reason")
    }

    @Test
    fun execute_getDeviceStateItems_failingScreenPrecondition_returnsError() = runTest {
        val failingScreenKey = "test_screen_failing_preconditions"
        val allowedScreenKey = "test_screen_allowed_preconditions"
        val prefOnFailingScreen = "test_pref_on_failing_screen"
        val prefOnAllowedScreen = "test_pref_on_allowed_screen"

        val failingScreen = object : PreferencesApiScreen(
            key = failingScreenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                precondition("Failing screen precondition") {
                    Custom("Screen precondition disallowed", Stability.UNSTABLE)
                }
                preference(
                    key = prefOnFailingScreen,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        val allowedScreen = object : PreferencesApiScreen(
            key = allowedScreenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                precondition("Allowed screen precondition") { Allowed }
                preference(
                    key = prefOnAllowedScreen,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        registerScreens(failingScreen, allowedScreen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(
            prefOnFailingScreen,
            failingScreenKey,
        )
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(
            prefOnAllowedScreen,
            allowedScreenKey,
        )

        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(prefOnAllowedScreen),
            createGetDeviceStateItemDoc(prefOnFailingScreen),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
            params,
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(2)
        val allowedItem = result.items.find { it.key == prefOnAllowedScreen }
        assertThat(allowedItem?.jsonValue).isEqualTo("true")
        val disallowedItem = result.items.find { it.key == prefOnFailingScreen }
        assertThat(disallowedItem?.jsonValue).isEqualTo("Error: Screen precondition disallowed")
    }

    @Test
    fun execute_getDeviceStateItems_screenWithAppFunctionNone_returnsError() = runTest {
        val normalScreenKey = "test_screen_normal"
        val noneScreenKey = "test_screen_none"
        val prefNormalKey = "test_pref_normal"
        val prefNoneKey = "test_pref_none"

        val normalScreen = object : PreferencesApiScreen(
            key = normalScreenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                preference(
                    key = prefNormalKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { true } }
                }
            }
        }
        val noneScreen = object : PreferencesApiScreen(
            key = noneScreenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                tags(APP_FUNCTION_NONE)
                preference(
                    key = prefNoneKey,
                    purpose = 1,
                    type = AnyBoolean,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { false } }
                }
            }
        }
        registerScreens(normalScreen, noneScreen)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefNormalKey, normalScreenKey)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefNoneKey, noneScreenKey)

        val params = createGetDeviceStateItemsParams(
            createGetDeviceStateItemDoc(prefNormalKey),
            createGetDeviceStateItemDoc(prefNoneKey),
        )

        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
            params
        ) as DeviceStateItemsProviderExecutorResult

        assertThat(result.items).hasSize(2)
        val normalItem = result.items.find { it.key == prefNormalKey }
        assertThat(normalItem?.jsonValue).isEqualTo("true")
        val noneItem = result.items.find { it.key == prefNoneKey }
        assertThat(noneItem?.purpose).isEqualTo("N/A")
        assertThat(noneItem?.jsonValue).isEqualTo("Error: Preference key not found")
    }

    @Test
    fun execute_getScreens_returnsScreenDetails() = runTest {
        val screenKey = "test_screen"
        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.ok,
        ) {}
        registerScreens(screen)

        val params = createGetDeviceStateScreensParams(screenKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
            params
        ) as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(1)
        assertThat(result.screens.first().screenKey).isEqualTo(screenKey)
    }

    @Test
    fun execute_getScreens_screenWithAppFunctionNone_returnsError() = runTest {
        val normalScreenKey = "test_screen_normal"
        val noneScreenKey = "test_screen_none"

        val normalScreen = object : PreferencesApiScreen(
            key = normalScreenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.ok,
        ) {}
        val noneScreen = object : PreferencesApiScreen(
            key = noneScreenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.ok,
        ) {
            init {
                tags(APP_FUNCTION_NONE)
            }
        }
        registerScreens(normalScreen, noneScreen)

        val params = createGetDeviceStateScreensParams(normalScreenKey, noneScreenKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
            params
        ) as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(2)
        val normalResult = result.screens.find { it.screenKey == normalScreenKey }
        assertThat(normalResult?.description).contains("OK")
        val noneResult = result.screens.find { it.screenKey == noneScreenKey }
        assertThat(noneResult?.description).isEqualTo("Error: Screen key not found")
        assertThat(noneResult?.intentUri).isEqualTo("N/A")
    }

    @Test
    fun execute_getScreens_multipleScreens_returnsMultipleScreenDetails() = runTest {
        val screenKey1 = "test_screen_1"
        val screenKey2 = "test_screen_2"

        val screen1 = object : PreferencesApiScreen(
            key = screenKey1,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.ok,
        ) {}
        val screen2 = object : PreferencesApiScreen(
            key = screenKey2,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.copy,
        ) {}
        registerScreens(screen1, screen2)

        val params = createGetDeviceStateScreensParams(screenKey1, screenKey2)
        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, params)
                    as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(2)
        val keys = result.screens.map { it.screenKey }
        assertThat(keys).containsExactly(screenKey1, screenKey2)
    }

    @Test
    fun execute_getScreens_parameterizedScreen_setsItemizationExtraAndSuppressesTitle() = runTest {
        val screenKey = "test_parameterized_screen"
        setupParameterizedScreen(screenKey = screenKey, purpose = android.R.string.ok)

        val params = createGetDeviceStateScreensParams(screenKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
            params
        ) as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(1)
        val screen = result.screens.first()
        assertThat(screen.screenKey).isEqualTo(screenKey)

        val parsedIntent = Intent.parseUri(screen.intentUri, Intent.URI_INTENT_SCHEME)
        assertThat(parsedIntent.getStringExtra(PreferenceScreenMetadata.EXTRA_ITEMIZATION))
            .isEqualTo("\$itemization")

        assertThat(screen.description).isEqualTo("OK")
    }

    @Test
    fun execute_getScreens_verifiesIntentUriAndDescriptionFormat() = runTest {
        val screenKey = "test_screen_detailed"
        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.ok,
        ) {
            init {
                precondition("Test screen access precondition") { Allowed }
            }
        }
        registerScreens(screen)

        val params = createGetDeviceStateScreensParams(screenKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
            params
        ) as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(1)
        val resultScreen = result.screens.first()
        assertThat(resultScreen.screenKey).isEqualTo(screenKey)

        val parsedIntent = Intent.parseUri(resultScreen.intentUri, Intent.URI_INTENT_SCHEME)
        assertThat(parsedIntent).isNotNull()
        assertThat(parsedIntent.getStringExtra(PreferenceScreenMetadata.EXTRA_ITEMIZATION)).isNull()

        assertThat(resultScreen.description).contains("OK")
        assertThat(resultScreen.description).contains("Test screen access precondition")
    }

    @Test
    fun execute_getScreens_invalidKey_returnsError() = runTest {
        val params = createGetDeviceStateScreensParams("nonexistent_screen")
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
            params
        ) as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(1)
        val screen = result.screens.first()
        assertThat(screen.screenKey).isEqualTo("nonexistent_screen")
        assertThat(screen.description).isEqualTo("Error: Screen key not found")
        assertThat(screen.intentUri).isEqualTo("N/A")
    }

    @Test
    fun execute_getScreens_stablePreconditionFailure_includesDisallowedReason() = runTest {
        val screenKey = "test_screen_stable_failure"
        val screen = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = android.R.string.ok,
        ) {
            init {
                precondition("Test screen access precondition") {
                    Custom("Access permanently unavailable", Stability.STABLE_UNTIL_APK_UPDATE)
                }
            }
        }
        registerScreens(screen)

        val params = createGetDeviceStateScreensParams(screenKey)
        val result = executor.execute(
            DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
            params
        ) as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(1)
        val resultScreen = result.screens.first()
        assertThat(resultScreen.description).contains("OK")
        assertThat(resultScreen.description).contains("Test screen access precondition")
        assertThat(resultScreen.description)
            .contains("This is permanently unavailable on this device due to: Access permanently unavailable.")
    }

    private fun createGetDeviceStateParams(
        key: String,
        itemizationKeys: List<String> = emptyList(),
    ): GenericDocument {
        val innerDoc = createGetDeviceStateItemDoc(key, itemizationKeys)
        return GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
            .setPropertyDocument("getDeviceStateItemParams", innerDoc)
            .build()
    }

    private fun createGetDeviceStateItemDoc(
        key: String,
        itemizationKeys: List<String> = emptyList(),
        id: String = key,
    ): GenericDocument {
        val docBuilder = GenericDocument.Builder<GenericDocument.Builder<*>>(
            "namespace",
            id,
            "GetDeviceStateItemParams",
        ).setPropertyString("key", key)

        if (itemizationKeys.isNotEmpty()) {
            docBuilder.setPropertyString("itemizationKeys", *itemizationKeys.toTypedArray())
        }
        return docBuilder.build()
    }

    private fun createGetDeviceStateItemsParams(
        vararg itemDocs: GenericDocument,
    ): GenericDocument {
        return GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
            .setPropertyDocument("getDeviceStateItemsParams", *itemDocs)
            .build()
    }

    private fun createGetDeviceStateScreensParams(
        vararg screenKeys: String,
    ): GenericDocument {
        val screenDocs = screenKeys.mapIndexed { index, screenKey ->
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                "namespace",
                "id_$index",
                "GetDeviceStateScreenParams",
            )
                .setPropertyString("screenKey", screenKey)
                .build()
        }

        return GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
            .setPropertyDocument("getDeviceStateScreensParams", *screenDocs.toTypedArray())
            .build()
    }

    private fun registerScreens(vararg screens: PreferencesApiScreen) {
        val testFactories = FixedArrayMap(screens.size) { initializer ->
            screens.sortedBy { it.key }.forEach { screen ->
                initializer.put(screen.key, PreferenceScreenMetadataFactory { screen })
            }
        }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = testFactories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = testFactories
    }

    private fun setupParameterizedScreen(
        screenKey: String = "test_screen_itemized",
        prefKey: String = "test_pref_itemized",
        paramName: String = PARAM_PACKAGE,
        paramValues: List<String> = listOf("com.android.chrome", "com.android.youtube"),
        purpose: Int = 0,
        onGet: (String) -> String = { it },
    ) {
        fun createScreen(params: ValidatedKeyParameters? = null) = object : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = purpose,
        ) {
            init {
                parameters {
                    parameter(
                        name = PARAM_PACKAGE,
                        purpose =
                            R.string.installed_app_detail_manage_app_unused_parameter_purpose,
                        required = true,
                        type = InstalledPackageName,
                    )
                    prepareSpaRoute { "test_route" }
                }
                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { onGet(parameters[paramName] ?: "") } }
                }
            }
        }.apply {
            if (params != null) {
                initializeParameters(params)
            }
        }

        val screenFactory =
            object : PreferenceScreenMetadataParameterizedFactory {
                override val parametersSchema = createScreen().parametersSchema!!

                override fun create(context: Context, args: Bundle) = createScreen()

                override fun createWithKeyParameters(
                    context: Context,
                    keyParameters: ValidatedKeyParameters,
                ) = createScreen(keyParameters)

                override fun parameters(context: Context) =
                    flowOf(Bundle().apply { putString(paramName, paramValues.firstOrNull() ?: "") })

                override fun keyParameters(
                    context: Context,
                    apiContext: ApiContext,
                ) = flowOf(parametersSchema.prepare(paramName to (paramValues.firstOrNull() ?: "")))
            }

        val testFactories =
            FixedArrayMap<String, PreferenceScreenMetadataFactory>(1) { initializer ->
                initializer.put(screenKey, screenFactory)
            }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = testFactories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = testFactories
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)
    }

    companion object {
        private const val PARAM_PACKAGE = "package"
    }
}
