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

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.fragment.app.Fragment
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateMetadataProviderExecutorResult
import com.android.settingslib.catalyst.flags.Flags
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.FixedArrayMap
import com.android.settingslib.metadata.IntroducedVersion
import com.android.settingslib.metadata.PreferenceScreenMetadataFactory
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.metadata.preferencesapi.types.IntInRange
import com.android.settingslib.testutils.GraphTestUtils.setRegistryFactories
import com.google.android.appfunctions.schema.common.v1.devicestate.ItemizationDetail
import com.google.android.appfunctions.schema.common.v1.devicestate.Sensitivity
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalystStateMetadataV2ProviderExecutorTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var executor: CatalystStateMetadataV2ProviderExecutor
    private lateinit var originalFactories: FixedArrayMap<String, PreferenceScreenMetadataFactory>
    private var originalAppFlags: Int = 0

    @Before
    fun setUp() {
        setFlagsRule.enableFlags(Flags.FLAG_SETTINGS_CATALYST_INFRA_UPDATE_26Q4)
        PreferenceScreenRegistry.clearForTesting()
        originalFactories = PreferenceScreenRegistry.apiPreferenceScreenFactories
        PreferenceScreenRegistry.apiContextGenerator = { _ ->
            object : ApiContext {
                override fun getString(resId: Int): String = "fake_string"
            }
        }
        executor = CatalystStateMetadataV2ProviderExecutor(context)
        originalAppFlags = context.applicationInfo.flags
    }

    @After
    fun tearDown() {
        PreferenceScreenRegistry.apiPreferenceScreenFactories = originalFactories
        PreferenceScreenRegistry.clearForTesting()
        context.applicationInfo.flags = originalAppFlags
    }

    @Test
    fun execute_returnsExpectedMetadata() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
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
                            get { execute { "val1" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            val screenMetadata = result.metadata.first()
            assertThat(screenMetadata.deviceStateItemsMetadata).hasSize(1)
            val itemMetadata = screenMetadata.deviceStateItemsMetadata.first()
            assertThat(itemMetadata.key).isEqualTo("test_screen/pref1")
            assertThat(itemMetadata.writable).isFalse()
            assertThat(itemMetadata.sensitivity).isNull()
            assertThat(itemMetadata.possibleValues).isEqualTo("itemization:AnyString")
            assertThat(itemMetadata.purpose)
                .isEqualTo(context.getString(R.string.preference_purpose))
        }
    }

    @Test
    fun execute_excludesAppFunctionNoneScreens() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "none_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        tags(PreferencesApiScreen.APP_FUNCTION_NONE)
                        preference(
                            key = "pref1",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val1" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).isEmpty()
        }
    }

    @Test
    fun execute_onPreferenceWithMustProvideUndoSensitivity_mapsSensitivityToMustProvideUndo() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "screen_key",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "undo_pref",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.MUST_PROVIDE_UNDO)
                            get { execute { "val" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val itemMetadata = result.metadata[0].deviceStateItemsMetadata[0]
            assertThat(itemMetadata.sensitivity).isEqualTo(Sensitivity.MUST_PROVIDE_UNDO)
        }
    }

    @Test
    fun execute_onPreferenceWithRequiresConfirmationSensitivity_mapsSensitivityToRequiresConfirmation() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "screen_key",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "confirm_pref",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)
                            get { execute { "val" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val itemMetadata = result.metadata[0].deviceStateItemsMetadata[0]
            assertThat(itemMetadata.sensitivity).isEqualTo(Sensitivity.REQUIRES_CONFIRMATION)
        }
    }

    @Test
    fun execute_mapsWritabilityCorrectly() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "write_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_writable",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val" } }
                            set { execute { _ -> } }
                        }
                        preference(
                            key = "pref_readonly",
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

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val items = result.metadata.first().deviceStateItemsMetadata
            val writableItem = items.first { it.key == "write_screen/pref_writable" }
            val readonlyItem = items.first { it.key == "write_screen/pref_readonly" }

            assertThat(writableItem.writable).isTrue()
            assertThat(readonlyItem.writable).isFalse()
        }
    }

    @Test
    fun execute_onBooleanPreference_returnsBool() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "bool_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_bool",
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

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val item = result.metadata.first().deviceStateItemsMetadata.first()
            assertThat(item.possibleValues).isEqualTo("itemization:AnyBoolean")
        }
    }

    @Test
    fun execute_onIntRangePreference_returnsIntegerWithRange() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "range_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_range",
                            purpose = R.string.preference_purpose,
                            type = IntInRange(min = 1, max = 100, step = 5),
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { 50 } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val item = result.metadata.first().deviceStateItemsMetadata.first()
            assertThat(item.possibleValues).isEqualTo("itemization:IntInRange:1:100:5")
        }
    }

    @Test
    fun execute_onFiniteOptionsPreference_returnsOptionsString() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "finite_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_finite",
                            purpose = R.string.preference_purpose,
                            type = TestEnumType,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "OPTION_1" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val item = result.metadata.first().deviceStateItemsMetadata.first()
            assertThat(item.possibleValues).isEqualTo("itemization:test_enum")
        }
    }

    @Test
    fun execute_onPreferenceWithPreconditions_includesPreconditionsInHintText() {
        runBlocking {
            setRegistryFactories(PreconditionsTestScreen())

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            val item = result.metadata.first().deviceStateItemsMetadata.first()
            assertThat(item.hintText)
                .contains(
                    "Preconditions to accessing: Screen precondition, Preference precondition."
                )
            assertThat(item.hintText).contains("Preconditions to getting: Get precondition.")
            assertThat(item.hintText).contains("Preconditions to setting: Set precondition.")
        }
    }

    @Test
    fun execute_onScreenWithPurpose_returnsPurposeAsDescription() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {}
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            assertThat(result.metadata.first().description)
                .isEqualTo(context.getString(R.string.preference_screen_purpose))
        }
    }

    @Test
    fun execute_onDebuggableBuildWithSetting_includesScreenKeyInDescription() {
        runBlocking {
            context.applicationInfo.flags =
                context.applicationInfo.flags or ApplicationInfo.FLAG_DEBUGGABLE
            Settings.Global.putInt(
                context.contentResolver,
                "com.android.settings.APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION",
                1,
            )
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {}
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata.first().description).contains("[key=test_screen]")
        }
    }

    @Test
    fun execute_onDebuggableBuildWithoutSetting_doesNotIncludeScreenKeyInDescription() {
        runBlocking {
            context.applicationInfo.flags =
                context.applicationInfo.flags or ApplicationInfo.FLAG_DEBUGGABLE
            Settings.Global.putInt(
                context.contentResolver,
                "com.android.settings.APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION",
                0,
            )
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {}
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata.first().description).doesNotContain("[key=test_screen]")
        }
    }

    @Test
    fun execute_onNonDebuggableBuildWithSetting_doesNotIncludeScreenKeyInDescription() {
        runBlocking {
            context.applicationInfo.flags =
                context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE.inv()
            Settings.Global.putInt(
                context.contentResolver,
                "com.android.settings.APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION",
                1,
            )
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {}
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata.first().description).doesNotContain("[key=test_screen]")
        }
    }

    @Test
    fun execute_onDoNotExposeScreen_doesNotIncludeAnyOfItsData() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "do_not_expose_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    override val sensitivityLevel = SensitivityLevel.DO_NOT_EXPOSE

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

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).isEmpty()
        }
    }

    @Test
    fun execute_onDoNotExposePreference_doesNotIncludeIt() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_exposed",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val" } }
                        }
                        preference(
                            key = "pref_hidden",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)
                            get { execute { "val" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            val items = result.metadata.first().deviceStateItemsMetadata
            assertThat(items.map { it.key }).containsExactly("test_screen/pref_exposed")
        }
    }

    @Test
    fun execute_includesItemizationTypes() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "screen_with_itemization",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_with_itemization",
                            purpose = R.string.preference_purpose,
                            type = TestEnumType,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "OPTION_1" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.itemizationTypes).hasSize(1)
            val itemizationType = result.itemizationTypes.first()
            assertThat(itemizationType.key).isEqualTo("test_enum")
            assertThat(itemizationType.hintText).isEqualTo("Test Enum Description")
            assertThat(itemizationType.values)
                .containsExactly(
                    ItemizationDetail(key = "OPTION_1", value = "Option 1"),
                    ItemizationDetail(key = "OPTION_2", value = "Option 2"),
                )
        }
    }

    @Test
    fun execute_onScreenWithMultiplePreferences_returnsAll() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "multi_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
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
                            get { execute { "val1" } }
                        }
                        preference(
                            key = "pref2",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val2" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            val items = result.metadata.first().deviceStateItemsMetadata
            assertThat(items.map { it.key })
                .containsExactly("multi_screen/pref1", "multi_screen/pref2")
        }
    }

    @Test
    fun execute_onScreenWithFlagDisabled_notIncluded() {
        runBlocking {
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "disabled_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    override fun isFlagEnabled(context: Context): Boolean = false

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

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).isEmpty()
        }
    }

    @Test
    fun execute_onScreenWithUiOnlyPreferences_returnsOnlyNonUiPreferencesAsDeviceStateItems() {
        runBlocking {
            // Set flag to EXCLUDE (1 is default, but setting it explicitly is safer)
            Settings.Global.putInt(
                context.contentResolver,
                "com.android.settings.EXCLUDE_UI_ONLY_PREFERENCES",
                1,
            )
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_ui_only",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            tags(UI_ONLY_PREFERENCE)
                            get { execute { "val" } }
                        }
                        preference(
                            key = "pref_normal",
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

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            val items = result.metadata.first().deviceStateItemsMetadata
            assertThat(items.map { it.key }).containsExactly("test_screen/pref_normal")
        }
    }

    @Test
    fun execute_withUiOnlyPreferenceInConfig_whenNotExcluding_doesNotReturnIt() {
        runBlocking {
            context.applicationInfo.flags =
                context.applicationInfo.flags or ApplicationInfo.FLAG_DEBUGGABLE
            Settings.Global.putInt(
                context.contentResolver,
                "com.android.settings.EXCLUDE_UI_ONLY_PREFERENCES",
                0,
            )
            val screen =
                object :
                    PreferencesApiScreen(
                        key = "test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_ui_only",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            tags(UI_ONLY_PREFERENCE)
                            get { execute { "val" } }
                        }
                    }
                }
            setRegistryFactories(screen)

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            val items = result.metadata.first().deviceStateItemsMetadata
            assertThat(items).isEmpty()
        }
    }

    @Test
    fun execute_withEnglishContext_extractsStringsInEnglish() {
        runBlocking {
            val englishConfig =
                Configuration(context.resources.configuration).apply { setLocale(Locale.US) }
            val englishContext = context.createConfigurationContext(englishConfig)
            val englishExecutor = CatalystStateMetadataV2ProviderExecutor(englishContext)

            val screen =
                object :
                    PreferencesApiScreen(
                        key = "locale_test_screen",
                        topLevelSettingsCategory = Category.SYSTEM,
                        spaRoutePrefix = "test_route",
                        purpose = R.string.preference_screen_purpose,
                    ) {
                    init {
                        preference(
                            key = "pref_key",
                            purpose = R.string.preference_purpose,
                            type = AnyString,
                            introducedVersion = IntroducedVersion.API_BAKLAVA,
                        ) {
                            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
                            get { execute { "val" } }
                            set {
                                precondition("disallowed_reason_check") {
                                    Custom(
                                        "Precondition failed in English",
                                        Stability.STABLE_UNTIL_APK_UPDATE,
                                    )
                                }
                                execute { _ -> }
                            }
                        }
                    }
                }

            setRegistryFactories(screen)

            val result =
                englishExecutor.execute(DeviceStateAppFunctionType.GET_METADATA, null)
                    as DeviceStateMetadataProviderExecutorResult

            assertThat(result.metadata).hasSize(1)
            val items = result.metadata.first().deviceStateItemsMetadata
            assertThat(items).hasSize(1)
            assertThat(items.first().hintText).contains("Precondition failed in English")
        }
    }

    private object TestEnumType : DirectFiniteOptionsType<String> {
        override val externalType = EType.String

        override fun getKey(): String = "test_enum"

        override fun getDescription(context: Context): String = "Test Enum Description"

        override suspend fun getOptions(
            context: Context,
            apiContext: ApiContext,
        ): List<Pair<SafetyAnnotated<String>, SafetyAnnotated<String>>> =
            listOf("OPTION_1".safe() to "Option 1".safe(), "OPTION_2".safe() to "Option 2".safe())
    }

    private class PreconditionsTestScreen :
        PreferencesApiScreen(
            key = "preconditions_screen",
            topLevelSettingsCategory = Category.SYSTEM,
            fragment = Fragment::class,
            purpose = R.string.preference_screen_purpose,
        ) {
        init {
            precondition("Screen precondition") { Allowed }

            preference(
                key = "pref_with_preconditions",
                purpose = R.string.preference_purpose,
                type = AnyString,
                introducedVersion = IntroducedVersion.API_BAKLAVA,
            ) {
                sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

                precondition("Preference precondition") { Allowed }
                get {
                    precondition("Get precondition") { Allowed }
                    execute { "value" }
                }
                set {
                    precondition("Set precondition") { Allowed }
                    execute {}
                }
            }
        }
    }
}
