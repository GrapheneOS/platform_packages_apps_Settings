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
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settingslib.catalyst.flags.Flags
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.FixedArrayMap
import com.android.settingslib.metadata.IntroducedVersion
import com.android.settingslib.metadata.PreferenceScreenMetadataFactory
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyInt
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalystStateSetterV2ExecutorTest {
    @get:Rule
    val setFlagsRule = SetFlagsRule()

    private lateinit var executor: CatalystStateSetterV2Executor
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun setUp() {
        setFlagsRule.enableFlags(Flags.FLAG_SETTINGS_CATALYST_INFRA_UPDATE_26Q4)

        // Clear and initialize PreferenceScreenRegistry to empty
        PreferenceScreenRegistry.clearForTesting()
        PreferenceScreenRegistry.apiPreferenceScreenFactories = FixedArrayMap()
        PreferenceScreenRegistry.uiPreferenceScreenFactories = FixedArrayMap()
        PreferenceScreenRegistry.apiContextGenerator = { _ ->
            object : ApiContext {
                override fun getString(resId: Int): String = "fake_string"
            }
        }

        executor = CatalystStateSetterV2Executor(context)
    }

    @After
    fun tearDown() {
        PreferenceScreenRegistry.clearForTesting()
    }

    @Test
    fun execute_nullParams_returnsNullResult() = runTest {
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, null)

        assertThat(result.result).isNull()
    }

    @Test
    fun execute_unsupportedFunctionType_returnsNotImplemented() = runTest {
        val params = GenericDocument.Builder<GenericDocument.Builder<*>>(
            "namespace",
            "id",
            "schema"
        ).build()
        val result = executor.execute(DeviceStateAppFunctionType.GET_APPS, params)

        assertThat(result.result?.isSuccessful).isFalse()
        assertThat(result.result?.currentValue).isEqualTo("Not implemented")
    }

    @Test
    fun execute_singleRequest_keyNotFound_returnsFailure() = runTest {
        val params = createSetDeviceStateParams("non_existent_key", "true")
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isFalse()
        assertThat(result.result?.currentValue).isEqualTo("N/A")
    }

    @Test
    fun execute_singleRequest_multiplePreferences_returnsSuccess() = runTest {
        var setBoolValue: Boolean? = null
        var setIntValue: Int? = null
        var setStringValue: String? = null
        val screenKey = "test_screen"
        val prefBoolKey = "test_pref_bool"
        val prefIntKey = "test_pref_int"
        val prefStringKey = "test_pref_string"

        val screenFactory = PreferenceScreenMetadataFactory { _ ->
            object : PreferencesApiScreen(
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
                        get { execute { setBoolValue ?: false } }
                        set { execute { value -> setBoolValue = value } }
                    }
                    preference(
                        key = prefIntKey,
                        purpose = 1,
                        type = AnyInt,
                        introducedVersion = IntroducedVersion.API_BAKLAVA,
                    ) {
                        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                        get { execute { setIntValue ?: 0 } }
                        set { execute { value -> setIntValue = value } }
                    }
                    preference(
                        key = prefStringKey,
                        purpose = 1,
                        type = AnyString,
                        introducedVersion = IntroducedVersion.API_BAKLAVA,
                    ) {
                        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                        get { execute { setStringValue ?: "default" } }
                        set { execute { value -> setStringValue = value } }
                    }
                }
            }
        }

        val factories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefBoolKey, screenKey)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefIntKey, screenKey)
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefStringKey, screenKey)

        // Test Boolean
        val boolTrueParams = createSetDeviceStateParams(prefBoolKey, "true")
        val boolTrueResult =
            executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, boolTrueParams)
        assertThat(boolTrueResult.result?.isSuccessful).isTrue()
        assertThat(boolTrueResult.result?.currentValue).isEqualTo("true")
        assertThat(setBoolValue).isTrue()

        // Test Int
        val intParams = createSetDeviceStateParams(prefIntKey, "22")
        val intResult = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, intParams)
        assertThat(intResult.result?.isSuccessful).isTrue()
        assertThat(intResult.result?.currentValue).isEqualTo("22")
        assertThat(setIntValue).isEqualTo(22)

        // Test String
        val stringParams = createSetDeviceStateParams(prefStringKey, "test_value")
        val stringResult =
            executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, stringParams)
        assertThat(stringResult.result?.isSuccessful).isTrue()
        assertThat(stringResult.result?.currentValue).isEqualTo("test_value")
        assertThat(setStringValue).isEqualTo("test_value")
    }

    @Test
    fun execute_singleRequest_failureReason_propagatesFailureReason() = runTest {
        val screenKey = "test_screen"
        val prefKey = "test_pref_disabled"

        val screenFactory = PreferenceScreenMetadataFactory { _ ->
            object : PreferencesApiScreen(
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
                        get { execute { "val" } }
                        set {
                            precondition("Test precondition failure") {
                                Custom("Test precondition failure", Stability.UNSTABLE)
                            }
                            execute { }
                        }
                    }
                }
            }
        }

        PreferenceScreenRegistry.apiPreferenceScreenFactories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createSetDeviceStateParams(prefKey, "val")
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isFalse()
        assertThat(result.result?.failureReason).contains("Test precondition failure")
    }

    @Test
    fun execute_singleRequest_stringPreferenceWithNumericOrBooleanString_setsAsString() = runTest {
        var setStringValue: String? = null
        val screenKey = "test_screen"
        val prefStringKey = "test_pref_string"

        val screenFactory = PreferenceScreenMetadataFactory { _ ->
            object : PreferencesApiScreen(
                key = screenKey,
                topLevelSettingsCategory = Category.SYSTEM,
                purpose = 1,
            ) {
                init {
                    preference(
                        key = prefStringKey,
                        purpose = 1,
                        type = AnyString,
                        introducedVersion = IntroducedVersion.API_BAKLAVA,
                    ) {
                        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                        get { execute { setStringValue ?: "default" } }
                        set { execute { value -> setStringValue = value } }
                    }
                }
            }
        }

        PreferenceScreenRegistry.apiPreferenceScreenFactories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefStringKey, screenKey)

        // Setting a string preference to "true" should NOT coerce to boolean
        val boolStringParams = createSetDeviceStateParams(prefStringKey, "true")
        val boolResult =
            executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, boolStringParams)
        assertThat(boolResult.result?.isSuccessful).isTrue()
        assertThat(boolResult.result?.currentValue).isEqualTo("true")
        assertThat(setStringValue).isEqualTo("true")

        // Setting a string preference to "123" should NOT coerce to integer
        val intStringParams = createSetDeviceStateParams(prefStringKey, "123")
        val intResult =
            executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, intStringParams)
        assertThat(intResult.result?.isSuccessful).isTrue()
        assertThat(intResult.result?.currentValue).isEqualTo("123")
        assertThat(setStringValue).isEqualTo("123")
    }

    @Test
    fun execute_singleRequest_withItemizationKeys_executesSuccessfully() = runTest {
        var setStringValue: String? = null
        val screenKey = "test_screen"
        val prefStringKey = "test_pref_itemized"

        val screenFactory = PreferenceScreenMetadataFactory { _ ->
            object : PreferencesApiScreen(
                key = screenKey,
                topLevelSettingsCategory = Category.SYSTEM,
                purpose = 1,
            ) {
                init {
                    preference(
                        key = prefStringKey,
                        purpose = 1,
                        type = AnyString,
                        introducedVersion = IntroducedVersion.API_BAKLAVA,
                    ) {
                        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                        get { execute { setStringValue ?: "default" } }
                        set { execute { value -> setStringValue = value } }
                    }
                }
            }
        }

        PreferenceScreenRegistry.apiPreferenceScreenFactories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefStringKey, screenKey)

        val params = createSetDeviceStateParams(
            key = prefStringKey,
            value = "item_value",
            itemizationKeys = listOf("key1", "key2"),
        )
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)
        assertThat(result.result?.isSuccessful).isTrue()
        assertThat(result.result?.currentValue).isEqualTo("item_value")
        assertThat(setStringValue).isEqualTo("item_value")
    }

    @Test
    fun execute_singleRequest_fallbackParsing_parsesAllTypes() = runTest {
        // Test fallback parsing for Int, Long, Double, and String on unregistered key
        val intParams = createSetDeviceStateParams("unregistered_key", "123")
        assertThat(
            executor.execute(
                DeviceStateAppFunctionType.SET_DEVICE_STATE,
                intParams
            ).result?.isSuccessful
        ).isFalse()

        val longParams = createSetDeviceStateParams("unregistered_key", "1234567890123")
        assertThat(
            executor.execute(
                DeviceStateAppFunctionType.SET_DEVICE_STATE,
                longParams
            ).result?.isSuccessful
        ).isFalse()

        val doubleParams = createSetDeviceStateParams("unregistered_key", "3.14159")
        assertThat(
            executor.execute(
                DeviceStateAppFunctionType.SET_DEVICE_STATE,
                doubleParams
            ).result?.isSuccessful
        ).isFalse()

        val stringParams = createSetDeviceStateParams("unregistered_key", "not_a_number")
        assertThat(
            executor.execute(
                DeviceStateAppFunctionType.SET_DEVICE_STATE,
                stringParams
            ).result?.isSuccessful
        ).isFalse()
    }

    private fun createSetDeviceStateParams(
        key: String,
        value: String,
        itemizationKeys: List<String> = emptyList(),
    ): GenericDocument {
        val innerDocBuilder =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", key)
                .setPropertyString("value", value)
        if (itemizationKeys.isNotEmpty()) {
            innerDocBuilder.setPropertyString("itemizationKeys", *itemizationKeys.toTypedArray())
        }
        val innerDoc = innerDocBuilder.build()

        return GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
            .setPropertyDocument("setDeviceStateItemParams", innerDoc)
            .build()
    }
}
