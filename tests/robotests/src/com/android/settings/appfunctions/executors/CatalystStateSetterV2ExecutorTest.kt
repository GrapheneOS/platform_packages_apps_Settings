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
import android.os.Bundle
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settingslib.catalyst.flags.Flags
import com.android.settingslib.datastore.ApiContext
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
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyInt
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.metadata.preferencesapi.types.GeneratedParameterType
import com.android.settingslib.metadata.preferencesapi.types.GeneratedValue
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
    fun execute_singleRequest_slashFormattedKey_returnsSuccess() = runTest {
        var setBoolValue: Boolean? = null
        val screenKey = "test_screen_slash"
        val prefKey = "test_pref_slash"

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
                        type = AnyBoolean,
                        introducedVersion = IntroducedVersion.API_BAKLAVA,
                    ) {
                        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                        get { execute { setBoolValue ?: false } }
                        set { execute { value -> setBoolValue = value } }
                    }
                }
            }
        }

        val factories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val fullKey = "$screenKey/$prefKey"
        val params = createSetDeviceStateParams(fullKey, "true")
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isTrue()
        assertThat(result.result?.currentValue).isEqualTo("true")
        assertThat(setBoolValue).isTrue()
    }

    private fun setupParameterizedScreen(
        screenKey: String = "param_screen_with_set",
        prefKey: String = "param_pref",
        paramName: String = "test_param_key",
        required: Boolean = true,
        onSet: (String, String) -> Unit = { _, _ -> },
        onGet: (String) -> String = { "val" },
    ) {
        val paramType = GeneratedParameterType("test parameter description") {
            listOf(
                GeneratedValue(
                    "parameter1".safe(),
                    "first parameter description".safe(),
                ),
                GeneratedValue(
                    "parameter2".safe(),
                    "second parameter description".safe(),
                ),
            )
        }

        class TestParamScreen : PreferencesApiScreen(
            key = screenKey,
            topLevelSettingsCategory = Category.SYSTEM,
            purpose = 1,
        ) {
            init {
                parameters {
                    parameter(paramName, 1, required = required, type = paramType)
                    prepareSpaRoute { "testRoute" }
                }

                preference(
                    key = prefKey,
                    purpose = 1,
                    type = AnyString,
                    introducedVersion = IntroducedVersion.API_BAKLAVA,
                ) {
                    sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                    get { execute { onGet(parameters[paramName] ?: "") } }
                    set {
                        execute { value ->
                            onSet(parameters[paramName] ?: "", value)
                        }
                    }
                }
            }
        }

        val screenFactory: PreferenceScreenMetadataFactory =
            object : PreferenceScreenMetadataParameterizedFactory {
                override val parametersSchema: KeyParametersSchema
                    get() = TestParamScreen().parametersSchema!!

                override fun keyParameters(
                    context: Context,
                    apiContext: ApiContext
                ): Flow<ValidatedKeyParameters> =
                    flowOf(parametersSchema.prepare(paramName to "parameter2"))

                override fun parameters(context: Context): Flow<Bundle> =
                    flowOf(Bundle().apply { putString(paramName, "parameter2") })

                override fun createWithKeyParameters(
                    context: Context,
                    keyParameters: ValidatedKeyParameters
                ): PreferenceScreenMetadata {
                    val screen = TestParamScreen()
                    screen.initializeParameters(keyParameters)
                    return screen
                }

                override fun create(context: Context, args: Bundle): PreferenceScreenMetadata =
                    createWithKeyParameters(context, parametersSchema.prepare(args))

                override fun create(context: Context): PreferenceScreenMetadata =
                    createWithKeyParameters(context, parametersSchema.prepareEmpty())
            }

        val factories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)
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

        setupNonParameterizedScreen(
            screenKey = "test_screen",
            prefKey = prefKey,
            preconditionReason = "Test precondition failure",
        )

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

    @Test
    fun execute_singleRequest_withItemizationKeys_dynamicallyResolvesParamName() = runTest {
        val paramPrefValue =
            mutableMapOf("parameter1" to "default", "parameter2" to "default")
        val prefKey = "param_pref"
        setupParameterizedScreen(
            prefKey = prefKey,
            onSet = { param, value -> paramPrefValue[param] = value },
            onGet = { param -> paramPrefValue[param]!! },
        )

        val params = createSetDeviceStateParams(prefKey, "new_val", listOf("parameter2"))
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isTrue()
        assertThat(result.result?.currentValue).isEqualTo("new_val")

        // check that only the requested parameter's associated value changed
        assertThat(paramPrefValue["parameter1"]).isEqualTo("default")
        assertThat(paramPrefValue["parameter2"]).isEqualTo("new_val")
    }

    @Test
    fun execute_singleRequest_slashFormattedKey_withItemizationKeys_returnsSuccess() = runTest {
        val paramPrefValue =
            mutableMapOf("parameter1" to "default", "parameter2" to "default")
        val screenKey = "param_screen_with_set"
        val prefKey = "param_pref"
        setupParameterizedScreen(
            screenKey = screenKey,
            prefKey = prefKey,
            onSet = { param, value -> paramPrefValue[param] = value },
            onGet = { param -> paramPrefValue[param]!! },
        )

        val fullKey = "$screenKey/$prefKey"
        val params = createSetDeviceStateParams(fullKey, "new_val", listOf("parameter2"))
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isTrue()
        assertThat(result.result?.currentValue).isEqualTo("new_val")

        // check that only the requested parameter's associated value changed
        assertThat(paramPrefValue["parameter1"]).isEqualTo("default")
        assertThat(paramPrefValue["parameter2"]).isEqualTo("new_val")
    }

    @Test
    fun execute_singleRequest_withItemizationKeys_paramNameNotFound_returnsFailure() = runTest {
        val prefKey = "non_param_pref"
        setupNonParameterizedScreen(
            screenKey = "non_param_screen",
            prefKey = prefKey,
        )

        val params = createSetDeviceStateParams(prefKey, "new_val", listOf("item_key"))
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isFalse()
        assertThat(result.result?.currentValue).isEqualTo("N/A")
        assertThat(result.result?.failureReason).contains("Cannot determine parameter name for preference: $prefKey")
    }

    @Test
    fun execute_singleRequest_appFunctionNoneScreen_returnsFailure() = runTest {
        var setValue: String? = null
        val screenKey = "none_screen"
        val prefKey = "test_pref_none"

        val screenFactory = PreferenceScreenMetadataFactory { _ ->
            object : PreferencesApiScreen(
                key = screenKey,
                topLevelSettingsCategory = Category.SYSTEM,
                purpose = 1,
            ) {
                init {
                    tags(APP_FUNCTION_NONE)
                    preference(
                        key = prefKey,
                        purpose = 1,
                        type = AnyString,
                        introducedVersion = IntroducedVersion.API_BAKLAVA,
                    ) {
                        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                        get { execute { setValue ?: "default" } }
                        set { execute { value -> setValue = value } }
                    }
                }
            }
        }

        val factories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)

        val params = createSetDeviceStateParams(prefKey, "new_value")
        val result = executor.execute(DeviceStateAppFunctionType.SET_DEVICE_STATE, params)

        assertThat(result.result?.isSuccessful).isFalse()
        assertThat(result.result?.currentValue).isEqualTo("N/A")
        assertThat(setValue).isNull()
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

    private fun setupNonParameterizedScreen(
        screenKey: String = "test_screen",
        prefKey: String = "test_pref",
        preconditionReason: String? = null,
        onSet: (String) -> Unit = {},
        onGet: () -> String = { "val" },
    ) {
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
                        get { execute { onGet() } }
                        set {
                            if (preconditionReason != null) {
                                precondition(preconditionReason) {
                                    Custom(preconditionReason, Stability.UNSTABLE)
                                }
                            }
                            execute { value -> onSet(value) }
                        }
                    }
                }
            }
        }

        val factories = FixedArrayMap(1) { initializer ->
            initializer.put(screenKey, screenFactory)
        }
        PreferenceScreenRegistry.apiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.uiPreferenceScreenFactories = factories
        PreferenceScreenRegistry.registerPreferenceToScreenMapping(prefKey, screenKey)
    }
}
