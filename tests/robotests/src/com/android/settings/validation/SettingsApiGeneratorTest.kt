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

package com.android.settings.validation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.PreferenceScreenCollector
import com.android.settings.connecteddevice.usb.UsbDetailsRepository
import com.android.settings.connecteddevice.usb.UsbFeatureProvider
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsApiGeneratorTest {

    private lateinit var context: Context
    private val jsonConfig = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val fakeFeatureFactory = FakeFeatureFactory.setupForTest()

        val mockUsbProvider = mock(UsbFeatureProvider::class.java)
        val mockUsbRepository = mock(UsbDetailsRepository::class.java)
        doReturn(mockUsbRepository).`when`(mockUsbProvider).usbDetailsRepository
        fakeFeatureFactory.mUsbFeatureProvider = mockUsbProvider

        val mockWifiProvider = fakeFeatureFactory.mWifiFeatureProvider
        val mockDataUsageRepository =
            mock(com.android.settings.wifi.repository.DataUsageRepository::class.java)
        doReturn(mockDataUsageRepository).`when`(mockWifiProvider).dataUsageRepository
    }

    @Test
    fun verifyApiJsonMatchesCodebase() {
        val generatedContract = generateContract()
        val generatedJson = jsonConfig.encodeToString(generatedContract)

        // Print the generated JSON to stdout so the wrapper script can capture it
        println("START_JSON_PAYLOAD")
        println(generatedJson)
        println("END_JSON_PAYLOAD")

        val possiblePaths =
            listOf(
                "src/com/android/settings/validation/settings_api.json",
                "packages/apps/Settings/src/com/android/settings/validation/settings_api.json",
            )
        var existingFile: File? = null
        for (path in possiblePaths) {
            val file = File(path)
            if (file.exists()) {
                existingFile = file
                break
            }
        }

        if (existingFile == null || !existingFile.exists()) {
            error(
                "Failure: settings_api.json not found. Please run ./generate_settings_api_json.sh locally to create it. For detailed instructions, see: packages/apps/Settings/src/com/android/settings/validation/README.md"
            )
        }

        val existingJson = existingFile.readText().trim()
        val normalizedGeneratedJson = generatedJson.trim()

        if (existingJson != normalizedGeneratedJson) {
            assertWithMessage(
                    "Failure: Settings Platform API definitions are out of sync. " +
                        "Please run ./generate_settings_api_json.sh locally to update settings_api.json and amend your commit. " +
                        "For instructions on how to fix this, see: packages/apps/Settings/src/com/android/settings/validation/README.md"
                )
                .that(normalizedGeneratedJson)
                .isEqualTo(existingJson)
        }
    }

    private fun generateContract(): ApiContractFile {
        val screens = mutableListOf<ApiScreenContract>()
        val preferences = mutableListOf<ApiPreferenceContract>()

        val factories = PreferenceScreenCollector.get()
        factories.forEach { screenKey, factory ->
            val screenMetadata =
                try {
                    factory.create(context)
                } catch (e: Exception) {
                    println("Skipping screen $screenKey due to instantiation failure: ${e.message}")
                    null
                }

            if (screenMetadata != null && screenMetadata is PreferencesApiScreen) {
                // Map Screen
                val parameters =
                    screenMetadata.parametersSchema
                        ?.getParameters()
                        ?.values
                        ?.map { def ->
                            ApiParamContract(
                                name = def.name,
                                type = def.type.getKey(),
                                purpose = resolveString(def.purpose),
                                required = def.required,
                            )
                        }
                        ?.sortedBy { it.name } ?: emptyList()
                val sensitivity = mapSensitivity(screenMetadata.sensitivityLevel)
                val permissions =
                    screenMetadata.screenPermissions?.toFlatStringList() ?: emptyList()
                val preconditions =
                    screenMetadata.screenPreconditions.map { it.getDescription(context) }.sorted()
                val purpose = resolveString(screenMetadata.purpose)

                screens.add(
                    ApiScreenContract(
                        screenKey = screenKey,
                        purpose = purpose,
                        parameters = parameters,
                        sensitivity = sensitivity,
                        permissions = permissions,
                        preconditions = preconditions,
                    )
                )

                // Map Preferences
                for (preference in screenMetadata.preferences) {
                    val prefKey = preference.key
                    val prefType = normalizeTypeKey(preference.type.getKey())
                    val prefPurpose = resolveString(preference.purpose)
                    val prefParameters =
                        preference
                            .getParametersSchema()
                            ?.getParameters()
                            ?.values
                            ?.map { def ->
                                ApiParamContract(
                                    name = def.name,
                                    type = normalizeTypeKey(def.type.getKey()),
                                    purpose = resolveString(def.purpose),
                                    required = def.required,
                                )
                            }
                            ?.sortedBy { it.name } ?: emptyList()
                    val prefSensitivity = mapSensitivity(preference.sensitivityLevel)

                    // Get Config
                    val getPermissions = preference.getReadPermissions(context).toFlatStringList()
                    val getPreconditions =
                        (preference.screenPreconditions +
                                preference.preconditions +
                                preference.get.preconditions)
                            .map { it.getDescription(context) }
                            .distinct()
                            .sorted()
                    val getContract = ApiAccessContract(getPermissions, getPreconditions)

                    // Set Config
                    val setContract =
                        preference.set?.let { setConfig ->
                            val setPermissions =
                                preference.getWritePermissions(context).toFlatStringList()
                            val setPreconditions =
                                (preference.screenPreconditions +
                                        preference.preconditions +
                                        setConfig.preconditions)
                                    .map { it.getDescription(context) }
                                    .toMutableList()
                            setConfig.valuePreconditions
                                .map { it.getDescription(context) }
                                .let { setPreconditions.addAll(it) }
                            ApiAccessContract(setPermissions, setPreconditions.distinct().sorted())
                        }

                    preferences.add(
                        ApiPreferenceContract(
                            screenKey = screenKey,
                            prefKey = prefKey,
                            type = prefType,
                            purpose = prefPurpose,
                            parameters = prefParameters,
                            sensitivity = prefSensitivity,
                            get = getContract,
                            set = setContract,
                            introducedVersion =
                                preference.introducedVersion.takeIf { it.isNotEmpty() },
                        )
                    )
                }
            }
        }

        // Sort for determinism
        val sortedScreens = screens.sortedBy { it.screenKey }
        val sortedPreferences = preferences.sortedWith(compareBy({ it.screenKey }, { it.prefKey }))

        return ApiContractFile(sortedScreens, sortedPreferences)
    }

    private fun resolveString(resId: Int): String {
        return if (resId != 0) {
            try {
                context.getString(resId)
            } catch (e: Exception) {
                ""
            }
        } else {
            ""
        }
    }

    private fun normalizeTypeKey(typeKey: String): String {
        val regex = Regex("""\b21[34]\d{7}\b""")
        return regex.replace(typeKey) { matchResult ->
            val resId = matchResult.value.toInt()
            try {
                context.resources.getResourceEntryName(resId)
            } catch (e: Exception) {
                matchResult.value
            }
        }
    }

    private fun mapSensitivity(level: Int): String {
        return when (level) {
            SensitivityLevel.NO_SENSITIVITY -> "NoSensitivity"
            SensitivityLevel.DO_NOT_EXPOSE -> "DoNotExpose"
            SensitivityLevel.MUST_PROVIDE_UNDO -> "MustProvideUndo"
            SensitivityLevel.REQUIRES_CONFIRMATION -> "RequiresConfirmation"
            SensitivityLevel.DEEP_LINK_ONLY -> "DeepLinkOnly"
            else -> "Unknown"
        }
    }

    private fun Permissions.toFlatStringList(): List<String> {
        val list = mutableListOf<String>()
        fun extract(p: Any) {
            when (p) {
                is String -> list.add(p)
                is Permissions -> p.forEach { extract(it) }
            }
        }
        this.forEach { extract(it) }
        return list.distinct().sorted()
    }

    @Test
    fun testApiPreferenceContractSerialization_omitsNullFields() {
        val contract =
            ApiPreferenceContract(
                screenKey = "test_screen",
                prefKey = "test_pref",
                type = "Boolean",
                purpose = "Test Purpose",
                parameters = emptyList(),
                sensitivity = "none",
                get = ApiAccessContract(emptyList(), emptyList()),
                set = null,
                introducedVersion = null,
            )
        val json = jsonConfig.encodeToString(contract)
        assertThat(json).doesNotContain("introducedVersion")
    }

    @Test
    fun testApiPreferenceContractSerialization_includesNonNullFields() {
        val contract =
            ApiPreferenceContract(
                screenKey = "test_screen",
                prefKey = "test_pref",
                type = "Boolean",
                purpose = "Test Purpose",
                parameters = emptyList(),
                sensitivity = "none",
                get = ApiAccessContract(emptyList(), emptyList()),
                set = null,
                introducedVersion = "api_37",
            )
        val json = jsonConfig.encodeToString(contract)
        assertThat(json).contains("\"introducedVersion\": \"api_37\"")
    }
}
