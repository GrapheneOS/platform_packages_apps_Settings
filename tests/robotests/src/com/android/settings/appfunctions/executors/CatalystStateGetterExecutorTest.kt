/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.android.org/licenses/LICENSE-2.0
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
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.android.settings.appfunctions.DeviceStateAppFunctionType
import com.android.settings.appfunctions.DeviceStateItemProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateItemsProviderExecutorResult
import com.android.settings.appfunctions.DeviceStateScreensProviderExecutorResult
import com.android.settingslib.graph.PreferenceGetterResponse
import com.android.settingslib.graph.proto.PreferenceErrorProto
import com.android.settingslib.graph.proto.PreferenceProto
import com.android.settingslib.graph.proto.PreferenceValueProto
import com.android.settingslib.metadata.FixedArrayMap
import com.android.settingslib.metadata.KeyParameters
import com.android.settingslib.metadata.KeyParametersSchema
import com.android.settingslib.metadata.PreferenceCoordinate
import com.android.settingslib.metadata.PreferenceScreenMetadata
import com.android.settingslib.metadata.PreferenceScreenMetadataFactory
import com.android.settingslib.metadata.PreferenceScreenMetadataParameterizedFactory
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.types.AnyString
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowPreferenceServiceClient::class])
class CatalystStateGetterExecutorTest {

    private lateinit var executor: CatalystStateGetterExecutor
    private lateinit var mockParameterizedFactory: PreferenceScreenMetadataParameterizedFactory
    private lateinit var mockUnparameterizedFactory: PreferenceScreenMetadataFactory
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun setUp() {
        ShadowPreferenceServiceClient.reset()
        executor = CatalystStateGetterExecutor(context)

        // Default to debuggable build for most tests
        ReflectionHelpers.setStaticField(Build::class.java, "TYPE", "userdebug")

        val parameterizedSchema = KeyParametersSchema { parameter("pkg", 0, type = AnyString) }
        mockParameterizedFactory = mock(PreferenceScreenMetadataParameterizedFactory::class.java)
        whenever(mockParameterizedFactory.parametersSchema).thenReturn(parameterizedSchema)

        mockUnparameterizedFactory = mock(PreferenceScreenMetadataFactory::class.java)

        // FixedArrayMap keys must be provided in sorted order
        val testFactories =
            FixedArrayMap<String, PreferenceScreenMetadataFactory>(3) { initializer ->
                initializer.put("invalid_key", mockParameterizedFactory)
                initializer.put("parameterized_screen", mockParameterizedFactory)
                initializer.put("unparameterized_screen", mockUnparameterizedFactory)
            }
        PreferenceScreenRegistry.apiPreferenceScreenFactories =
            PreferenceScreenRegistry.apiPreferenceScreenFactories.merge(testFactories)
        PreferenceScreenRegistry.uiPreferenceScreenFactories =
            PreferenceScreenRegistry.uiPreferenceScreenFactories.merge(testFactories)
    }

    @Test
    fun execute_validItemizedParams_returnsSuccessResult() = runTest {
        val proto =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(true).build())
                .build()

        val keyParameters = KeyParameters(mapOf("pkg" to "com.android.chrome"))
        val coord = PreferenceCoordinate("parameterized_screen", keyParameters, "key")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap<PreferenceCoordinate, Int>(),
                preferences = mapOf<PreferenceCoordinate, PreferenceProto>(coord to proto),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "parameterized_screen/key")
                .setPropertyString("itemizationKeys", "com.android.chrome")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key)
            .isEqualTo("parameterized_screen/key:itemized[\"com.android.chrome\"]")
        assertThat(result.result?.deviceStateItem?.purpose)
            .isEqualTo("parameterized_screen/key:itemized[\"com.android.chrome\"]")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("true")
    }

    @Test
    fun execute_validUnitemizedParams_returnsSuccessResult() = runTest {
        val proto =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(false).build())
                .setPurpose(android.R.string.ok)
                .build()

        val coord = PreferenceCoordinate("unparameterized_screen", "key")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap<PreferenceCoordinate, Int>(),
                preferences = mapOf<PreferenceCoordinate, PreferenceProto>(coord to proto),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "unparameterized_screen/key")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo("unparameterized_screen/key")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("false")
        assertThat(result.result?.deviceStateItem?.purpose).isEqualTo("OK")
    }

    @Test
    fun execute_validParams_batchGet_returnsSuccessResult() = runTest {
        val proto1 =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(true).build())
                .setPurpose(android.R.string.ok)
                .build()
        val proto2 =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setStringValue("value2").build())
                .build()

        val coord1 = PreferenceCoordinate("unparameterized_screen", "key1")
        val coord2 = PreferenceCoordinate("unparameterized_screen", "key2")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap(),
                preferences = mapOf(coord1 to proto1, coord2 to proto2),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val itemParam1 =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id1",
                    "GetDeviceStateItemParams",
                )
                .setPropertyString("key", "unparameterized_screen/key1")
                .build()
        val itemParam2 =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id2",
                    "GetDeviceStateItemParams",
                )
                .setPropertyString("key", "unparameterized_screen/key2")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemsParams", itemParam1, itemParam2)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS, params)
                as DeviceStateItemsProviderExecutorResult

        assertThat(result).isNotNull()
        assertThat(result.items).hasSize(2)

        val item1 = result.items.find { it.key == "unparameterized_screen/key1" }
        assertThat(item1).isNotNull()
        assertThat(item1?.jsonValue).isEqualTo("true")
        assertThat(item1?.purpose).isEqualTo("OK")

        val item2 = result.items.find { it.key == "unparameterized_screen/key2" }
        assertThat(item2).isNotNull()
        assertThat(item2?.jsonValue).isEqualTo("value2")
        assertThat(item2?.purpose).isEqualTo("unparameterized_screen/key2")
    }

    @Test
    fun execute_validItemizedParams_batchGet_returnsSuccessResult() = runTest {
        val proto1 =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(true).build())
                .build()
        val proto2 =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(false).build())
                .build()

        val keyParameters1 = KeyParameters(mapOf("pkg" to "com.android.chrome"))
        val keyParameters2 = KeyParameters(mapOf("pkg" to "com.android.youtube"))

        val coord1 = PreferenceCoordinate("parameterized_screen", keyParameters1, "key1")
        val coord2 = PreferenceCoordinate("parameterized_screen", keyParameters2, "key2")

        val response =
            PreferenceGetterResponse(
                errors = emptyMap(),
                preferences = mapOf(coord1 to proto1, coord2 to proto2),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val itemParam1 =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id1",
                    "GetDeviceStateItemParams",
                )
                .setPropertyString("key", "parameterized_screen/key1")
                .setPropertyString("itemizationKeys", "com.android.chrome")
                .build()
        val itemParam2 =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id2",
                    "GetDeviceStateItemParams",
                )
                .setPropertyString("key", "parameterized_screen/key2")
                .setPropertyString("itemizationKeys", "com.android.youtube")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemsParams", itemParam1, itemParam2)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS, params)
                as DeviceStateItemsProviderExecutorResult

        assertThat(result).isNotNull()
        assertThat(result.items).hasSize(2)

        val item1 =
            result.items.find {
                it.key == "parameterized_screen/key1:itemized[\"com.android.chrome\"]"
            }
        assertThat(item1).isNotNull()
        assertThat(item1?.jsonValue).isEqualTo("true")

        val item2 =
            result.items.find {
                it.key == "parameterized_screen/key2:itemized[\"com.android.youtube\"]"
            }
        assertThat(item2).isNotNull()
        assertThat(item2?.jsonValue).isEqualTo("false")
    }

    @Test
    fun execute_missingParams_throwsException() = runTest {
        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, null) }
            }
        assertThat(exception.message).isEqualTo("Provided params are null.")
    }

    @Test
    fun execute_invalidKey_throwsException() = runTest {
        val coord = PreferenceCoordinate("invalid_key", "invalid_key")
        val response =
            PreferenceGetterResponse(
                errors = mapOf(coord to 1), // 1 is NOT_FOUND
                preferences = emptyMap(),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "invalid_key")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                }
            }
        assertThat(exception.message).isEqualTo("Key [invalid_key] not found")
    }

    @Test
    fun execute_protoContainsError_returnsErrorInResult() = runTest {
        val proto =
            PreferenceProto.newBuilder()
                .setValue(
                    PreferenceValueProto.newBuilder()
                        .setError(
                            PreferenceErrorProto.newBuilder()
                                .setError("Preconditions failed")
                                .build()
                        )
                )
                .build()

        val coord = PreferenceCoordinate("screen_key", "pref_key")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap<PreferenceCoordinate, Int>(),
                preferences = mapOf<PreferenceCoordinate, PreferenceProto>(coord to proto),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "screen_key/pref_key")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo("screen_key/pref_key")
        assertThat(result.result?.deviceStateItem?.jsonValue)
            .isEqualTo("Error: Preconditions failed")
    }

    @Test
    fun execute_getScreens_returnsSuccessResult() = runTest {
        val mockScreen = mock(PreferenceScreenMetadata::class.java)
        whenever(mockScreen.key).thenReturn("unparameterized_screen")
        whenever(mockScreen.getScreenTitle(context)).thenReturn("Unparameterized Screen Title")
        whenever(mockScreen.purpose).thenReturn(android.R.string.copy)
        whenever(mockScreen.sensitivityLevel).thenReturn(SensitivityLevel.NO_SENSITIVITY)
        whenever(mockScreen.tags(context)).thenReturn(emptyArray())
        whenever(mockScreen.isFlagEnabled(context)).thenReturn(true)

        whenever(mockUnparameterizedFactory.create(context)).thenReturn(mockScreen)

        val itemParam =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id1",
                    "GetDeviceStateScreenParams",
                )
                .setPropertyString("screenKey", "unparameterized_screen")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateScreensParams", itemParam)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, params)
                as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(1)
        val screen = result.screens.first()
        assertThat(screen.description).contains("Unparameterized Screen Title")
        assertThat(screen.description).contains("Copy")
        assertThat(screen.intentUri).contains("unparameterized_screen")
        assertThat(screen.screenKey).isEqualTo("unparameterized_screen")
    }

    @Test
    fun execute_getScreens_invalidKey_throwsException() = runTest {
        val itemParam =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id1",
                    "GetDeviceStateScreenParams",
                )
                .setPropertyString("screenKey", "invalid_screen")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateScreensParams", itemParam)
                .build()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, params)
            }
        }
    }

    @Test
    fun execute_getScreens_multipleKeys_returnsInSameOrder() = runTest {
        val mockScreen1 = mock(PreferenceScreenMetadata::class.java)
        whenever(mockScreen1.key).thenReturn("screen1")
        whenever(mockScreen1.getScreenTitle(context)).thenReturn("Title 1")
        whenever(mockScreen1.purpose).thenReturn(android.R.string.copy)
        whenever(mockScreen1.sensitivityLevel).thenReturn(SensitivityLevel.NO_SENSITIVITY)
        whenever(mockScreen1.tags(context)).thenReturn(emptyArray())
        whenever(mockScreen1.isFlagEnabled(context)).thenReturn(true)

        val mockScreen2 = mock(PreferenceScreenMetadata::class.java)
        whenever(mockScreen2.key).thenReturn("screen2")
        whenever(mockScreen2.getScreenTitle(context)).thenReturn("Title 2")
        whenever(mockScreen2.purpose).thenReturn(android.R.string.paste)
        whenever(mockScreen2.sensitivityLevel).thenReturn(SensitivityLevel.NO_SENSITIVITY)
        whenever(mockScreen2.tags(context)).thenReturn(emptyArray())
        whenever(mockScreen2.isFlagEnabled(context)).thenReturn(true)

        val factory1 = mock(PreferenceScreenMetadataFactory::class.java)
        whenever(factory1.create(context)).thenReturn(mockScreen1)
        val factory2 = mock(PreferenceScreenMetadataFactory::class.java)
        whenever(factory2.create(context)).thenReturn(mockScreen2)

        val testFactories =
            FixedArrayMap<String, PreferenceScreenMetadataFactory>(2) { initializer ->
                initializer.put("screen1", factory1)
                initializer.put("screen2", factory2)
            }

        PreferenceScreenRegistry.apiPreferenceScreenFactories =
            PreferenceScreenRegistry.apiPreferenceScreenFactories.merge(testFactories)
        PreferenceScreenRegistry.uiPreferenceScreenFactories =
            PreferenceScreenRegistry.uiPreferenceScreenFactories.merge(testFactories)

        val itemParam1 =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id1",
                    "GetDeviceStateScreenParams",
                )
                .setPropertyString("screenKey", "screen1")
                .build()
        val itemParam2 =
            GenericDocument.Builder<GenericDocument.Builder<*>>(
                    "namespace",
                    "id2",
                    "GetDeviceStateScreenParams",
                )
                .setPropertyString("screenKey", "screen2")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateScreensParams", itemParam1, itemParam2)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, params)
                as DeviceStateScreensProviderExecutorResult

        assertThat(result.screens).hasSize(2)
        assertThat(result.screens[0].description).contains("Title 1")
        assertThat(result.screens[0].screenKey).isEqualTo("screen1")
        assertThat(result.screens[1].description).contains("Title 2")
        assertThat(result.screens[1].screenKey).isEqualTo("screen2")

        // Test in reverse order to ensure it matches the input order
        val paramsReverse =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateScreensParams", itemParam2, itemParam1)
                .build()

        val resultReverse =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS, paramsReverse)
                as DeviceStateScreensProviderExecutorResult

        assertThat(resultReverse.screens).hasSize(2)
        assertThat(resultReverse.screens[0].description).contains("Title 2")
        assertThat(resultReverse.screens[0].screenKey).isEqualTo("screen2")
        assertThat(resultReverse.screens[1].description).contains("Title 1")
        assertThat(resultReverse.screens[1].screenKey).isEqualTo("screen1")
    }

    @Test
    fun execute_invalidPurposeResourceId_fallsBackToKey() = runTest {
        val proto =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(false).build())
                .setPurpose(999999) // Invalid resource ID
                .build()

        val coord = PreferenceCoordinate("unparameterized_screen", "key")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap<PreferenceCoordinate, Int>(),
                preferences = mapOf<PreferenceCoordinate, PreferenceProto>(coord to proto),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "unparameterized_screen/key")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo("unparameterized_screen/key")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("false")
        // Should fall back to key because purpose resource was not found
        assertThat(result.result?.deviceStateItem?.purpose).isEqualTo("unparameterized_screen/key")
    }

    @Test
    fun execute_purposeResourceIdZero_fallsBackToKey() = runTest {
        val proto =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(false).build())
                .setPurpose(0) // Explicitly set to 0
                .build()

        val coord = PreferenceCoordinate("unparameterized_screen", "key")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap<PreferenceCoordinate, Int>(),
                preferences = mapOf<PreferenceCoordinate, PreferenceProto>(coord to proto),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "unparameterized_screen/key")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo("unparameterized_screen/key")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("false")
        // Should fall back to key because purpose resource ID is 0
        assertThat(result.result?.deviceStateItem?.purpose).isEqualTo("unparameterized_screen/key")
    }

    @Test
    fun execute_unparameterizedScreenWithItemizationKeys_returnsUnitemizedKey() = runTest {
        val proto =
            PreferenceProto.newBuilder()
                .setValue(PreferenceValueProto.newBuilder().setBooleanValue(true).build())
                .build()

        val coord =
            PreferenceCoordinate("unparameterized_screen", keyParameters = null, key = "key")
        val response =
            PreferenceGetterResponse(
                errors = emptyMap<PreferenceCoordinate, Int>(),
                preferences = mapOf<PreferenceCoordinate, PreferenceProto>(coord to proto),
            )
        ShadowPreferenceServiceClient.mockGetterResponse = response

        val innerDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyString("key", "unparameterized_screen/key")
                .setPropertyString("itemizationKeys", "com.android.chrome")
                .build()
        val params =
            GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                .setPropertyDocument("getDeviceStateItemParams", innerDoc)
                .build()

        val result =
            executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE, params)
                as DeviceStateItemProviderExecutorResult

        assertThat(result.result).isNotNull()
        assertThat(result.result?.deviceStateItem?.key).isEqualTo("unparameterized_screen/key")
        assertThat(result.result?.deviceStateItem?.purpose).isEqualTo("unparameterized_screen/key")
        assertThat(result.result?.deviceStateItem?.jsonValue).isEqualTo("true")
    }

    @Test
    fun execute_unparameterizedScreenWithItemizationKeys_batchGet_returnsUnitemizedKeys() =
        runTest {
            val proto1 =
                PreferenceProto.newBuilder()
                    .setValue(PreferenceValueProto.newBuilder().setBooleanValue(true).build())
                    .build()
            val proto2 =
                PreferenceProto.newBuilder()
                    .setValue(PreferenceValueProto.newBuilder().setBooleanValue(false).build())
                    .build()

            val coord1 =
                PreferenceCoordinate("unparameterized_screen", keyParameters = null, key = "key1")
            val coord2 =
                PreferenceCoordinate("unparameterized_screen", keyParameters = null, key = "key2")

            val response =
                PreferenceGetterResponse(
                    errors = emptyMap<PreferenceCoordinate, Int>(),
                    preferences =
                        mapOf<PreferenceCoordinate, PreferenceProto>(
                            coord1 to proto1,
                            coord2 to proto2,
                        ),
                )
            ShadowPreferenceServiceClient.mockGetterResponse = response

            val itemParam1 =
                GenericDocument.Builder<GenericDocument.Builder<*>>(
                        "namespace",
                        "id1",
                        "GetDeviceStateItemParams",
                    )
                    .setPropertyString("key", "unparameterized_screen/key1")
                    .setPropertyString("itemizationKeys", "com.android.chrome")
                    .build()
            val itemParam2 =
                GenericDocument.Builder<GenericDocument.Builder<*>>(
                        "namespace",
                        "id2",
                        "GetDeviceStateItemParams",
                    )
                    .setPropertyString("key", "unparameterized_screen/key2")
                    .setPropertyString("itemizationKeys", "com.android.youtube")
                    .build()
            val params =
                GenericDocument.Builder<GenericDocument.Builder<*>>("namespace", "id", "schema")
                    .setPropertyDocument("getDeviceStateItemsParams", itemParam1, itemParam2)
                    .build()

            val result =
                executor.execute(DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS, params)
                    as DeviceStateItemsProviderExecutorResult

            assertThat(result).isNotNull()
            assertThat(result.items).hasSize(2)

            val item1 = result.items.find { it.key == "unparameterized_screen/key1" }
            assertThat(item1).isNotNull()
            assertThat(item1?.jsonValue).isEqualTo("true")

            val item2 = result.items.find { it.key == "unparameterized_screen/key2" }
            assertThat(item2).isNotNull()
            assertThat(item2?.jsonValue).isEqualTo("false")
        }
}
