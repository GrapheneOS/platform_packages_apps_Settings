/*
 * Copyright 2025 The Android Open Source Project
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

package com.android.settings.appfunctions

import android.app.KeyguardManager
import android.app.appfunctions.AppFunctionException
import android.app.appfunctions.ExecuteAppFunctionRequest
import android.app.appfunctions.ExecuteAppFunctionResponse
import android.app.appsearch.GenericDocument
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.SigningInfo
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.appfunctions.executors.DeviceStateExecutor
import com.android.settings.appfunctions.executors.DeviceStateExecutorResult
import com.android.settings.metrics.toMetricsId
import com.android.settingslib.metadata.AppFunctionMetricsLoggerInterface
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItem
import com.google.android.appfunctions.schema.common.v1.devicestate.DeviceStateItemResponse
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class AbstractDeviceStateAppFunctionServiceTest {

    @get:Rule val mockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mockProvider: DeviceStateExecutor
    @Mock
    private lateinit var mockCallback:
        OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException>
    @Mock private lateinit var mockMetricsLogger: AppFunctionMetricsLoggerInterface

    private lateinit var service: TestDeviceStateAppFunctionService

    private class TestExecutor : DeviceStateExecutor {
        val executedLatch = CountDownLatch(1)
        var executeCalled = false

        override suspend fun execute(
            appFunctionType: DeviceStateAppFunctionType,
            params: GenericDocument?,
        ): DeviceStateExecutorResult {
            executeCalled = true
            executedLatch.countDown()
            return DeviceStateProviderExecutorResult(emptyList())
        }
    }

    // Test implementation of the abstract class that allows injecting mocks
    private class TestDeviceStateAppFunctionService(
        override val deviceStateProviderExecutors: List<DeviceStateExecutor>,
        private val logger: AppFunctionMetricsLoggerInterface,
        context: Context = createDeviceStateContext(isDeviceLocked = false),
    ) : AbstractDeviceStateAppFunctionService() {
        override val metricsLogger: AppFunctionMetricsLoggerInterface
            get() = logger

        override val deviceStateItemProviderExecutors: List<DeviceStateExecutor>
            get() = deviceStateProviderExecutors

        override val deviceStateScreenProviderExecutors: List<DeviceStateExecutor>
            get() = deviceStateProviderExecutors

        override val deviceStateMetadataProviderExecutors: List<DeviceStateExecutor>
            get() = deviceStateProviderExecutors

        override val deviceStateSetterExecutors: List<DeviceStateExecutor>
            get() = deviceStateProviderExecutors

        override var executionTimeoutMs: Long = 30000L

        override val aggregators: Map<DeviceStateAppFunctionType, DeviceStateAggregator> by lazy {
            mapOf(
                DeviceStateAppFunctionType.GET_UNCATEGORIZED to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_STORAGE to deviceStateProviderAggregator,
                DeviceStateAppFunctionType.GET_DEVICE_STATE to deviceStateItemProviderAggregator,
            )
        }

        init {
            // Attach a base context to allow applicationContext to be used
            attachBaseContext(context)
        }
    }

    @Before
    fun setUp() {
        service = TestDeviceStateAppFunctionService(listOf(mockProvider), mockMetricsLogger)
        service.onCreate()
    }

    @Test
    fun onExecuteFunction_invalidFunctionId_logsError() {
        val request = ExecuteAppFunctionRequest.Builder("test.package", "invalidFunction").build()
        val latch = CountDownLatch(1)
        doAnswer {
                latch.countDown()
                null
            }
            .whenever(mockCallback)
            .onError(any())

        service.onExecuteFunction(
            request,
            "test.package",
            SigningInfo(),
            CancellationSignal(),
            mockCallback,
        )
        assertTrue("Callback timed out", latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS))

        verify(mockMetricsLogger)
            .logAppFunctionError(
                "test.package",
                AppFunctionException.ERROR_FUNCTION_NOT_FOUND,
                service.applicationContext,
                null,
                emptyList(),
            )
    }

    @Test
    fun onExecuteFunction_validFunctionId_logsSuccess() {
        val request =
            ExecuteAppFunctionRequest.Builder("test.package", "getUncategorizedDeviceState").build()
        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenReturn(DeviceStateProviderExecutorResult(emptyList()))
        }
        val latch = CountDownLatch(1)
        doAnswer {
                latch.countDown()
                null
            }
            .whenever(mockCallback)
            .onResult(any())

        service.onExecuteFunction(
            request,
            "test.package",
            SigningInfo(),
            CancellationSignal(),
            mockCallback,
        )
        assertTrue("Callback timed out", latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS))

        verify(mockMetricsLogger)
            .logAppFunction(
                eq(DeviceStateAppFunctionType.GET_UNCATEGORIZED.toMetricsId()),
                eq("test.package"),
                any(),
                eq(service.applicationContext),
                eq(emptyList()),
            )
    }

    @Test
    fun onExecuteFunction_deviceLocked_logsError() {
        val testExecutor = TestExecutor()
        val lockedService =
            TestDeviceStateAppFunctionService(
                listOf(testExecutor),
                mockMetricsLogger,
                createDeviceStateContext(isDeviceLocked = true),
            )
        lockedService.onCreate()

        val request =
            ExecuteAppFunctionRequest.Builder("test.package", "getUncategorizedDeviceState").build()
        val latch = CountDownLatch(1)
        doAnswer {
                latch.countDown()
                null
            }
            .whenever(mockCallback)
            .onError(any())

        lockedService.onExecuteFunction(
            request,
            "test.package",
            SigningInfo(),
            CancellationSignal(),
            mockCallback,
        )
        assertTrue("Callback timed out", latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS))

        assertFalse(
            "Provider must not execute when device is locked",
            testExecutor.executedLatch.await(500, TimeUnit.MILLISECONDS),
        )
        assertThat(testExecutor.executeCalled).isFalse()

        val captor = argumentCaptor<AppFunctionException>()
        verify(mockCallback).onError(captor.capture())
        assertThat(captor.firstValue.errorCode).isEqualTo(AppFunctionException.ERROR_DENIED)
        assertThat(captor.firstValue.errorMessage)
            .isEqualTo(
                "Attempting to execute a device state app function while the device is locked."
            )
        verifyNoMoreInteractions(mockCallback)

        verify(mockMetricsLogger)
            .logAppFunctionError(
                "test.package",
                AppFunctionException.ERROR_DENIED,
                lockedService.applicationContext,
                DeviceStateAppFunctionType.GET_UNCATEGORIZED.toMetricsId(),
                emptyList(),
            )
        verifyNoMoreInteractions(mockMetricsLogger)
    }

    @Test
    fun onExecuteFunction_deviceLocked_requestInitiatedWhileUnlockedTrue_executesFunction() {
        val testExecutor = TestExecutor()
        val lockedService =
            TestDeviceStateAppFunctionService(
                listOf(testExecutor),
                mockMetricsLogger,
                createDeviceStateContext(isDeviceLocked = true),
            )
        lockedService.onCreate()

        val innerParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyBoolean("requestInitiatedWhileUnlocked", true)
                .build()
        val topLevelParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("getUncategorizedDeviceStateParams", innerParams)
                .build()
        val request =
            ExecuteAppFunctionRequest.Builder("test.package", "getUncategorizedDeviceState")
                .setParameters(topLevelParams)
                .build()

        val latch = CountDownLatch(1)
        doAnswer {
                latch.countDown()
                null
            }
            .whenever(mockCallback)
            .onResult(any())

        lockedService.onExecuteFunction(
            request,
            "test.package",
            SigningInfo(),
            CancellationSignal(),
            mockCallback,
        )
        assertTrue("Callback timed out", latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS))

        assertTrue(
            "Provider must execute when request was initiated while unlocked",
            testExecutor.executedLatch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS),
        )
        assertThat(testExecutor.executeCalled).isTrue()

        verify(mockCallback).onResult(any())
        verifyNoMoreInteractions(mockCallback)

        verify(mockMetricsLogger)
            .logAppFunction(
                eq(DeviceStateAppFunctionType.GET_UNCATEGORIZED.toMetricsId()),
                eq("test.package"),
                any(),
                eq(lockedService.applicationContext),
                eq(emptyList()),
            )
    }

    @Test
    fun onExecuteFunction_deviceLocked_requestInitiatedWhileUnlockedFalse_logsError() {
        val testExecutor = TestExecutor()
        val lockedService =
            TestDeviceStateAppFunctionService(
                listOf(testExecutor),
                mockMetricsLogger,
                createDeviceStateContext(isDeviceLocked = true),
            )
        lockedService.onCreate()

        val innerParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyBoolean("requestInitiatedWhileUnlocked", false)
                .build()
        val topLevelParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("getUncategorizedDeviceStateParams", innerParams)
                .build()
        val request =
            ExecuteAppFunctionRequest.Builder("test.package", "getUncategorizedDeviceState")
                .setParameters(topLevelParams)
                .build()

        val latch = CountDownLatch(1)
        doAnswer {
                latch.countDown()
                null
            }
            .whenever(mockCallback)
            .onError(any())

        lockedService.onExecuteFunction(
            request,
            "test.package",
            SigningInfo(),
            CancellationSignal(),
            mockCallback,
        )
        assertTrue("Callback timed out", latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS))

        assertFalse(
            "Provider must not execute when device is locked",
            testExecutor.executedLatch.await(500, TimeUnit.MILLISECONDS),
        )
        assertThat(testExecutor.executeCalled).isFalse()

        val captor = argumentCaptor<AppFunctionException>()
        verify(mockCallback).onError(captor.capture())
        assertThat(captor.firstValue.errorCode).isEqualTo(AppFunctionException.ERROR_DENIED)
        assertThat(captor.firstValue.errorMessage)
            .isEqualTo(
                "Attempting to execute a device state app function while the device is locked."
            )
        verifyNoMoreInteractions(mockCallback)

        verify(mockMetricsLogger)
            .logAppFunctionError(
                "test.package",
                AppFunctionException.ERROR_DENIED,
                lockedService.applicationContext,
                DeviceStateAppFunctionType.GET_UNCATEGORIZED.toMetricsId(),
                emptyList(),
            )
        verifyNoMoreInteractions(mockMetricsLogger)
    }

    @Test
    fun onExecuteFunction_getDeviceState_extractsTargetKey() {
        val paramDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "display/dark_ui_mode")
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("getDeviceStateItemParams", paramDoc)
                .build()
        val request =
            ExecuteAppFunctionRequest.Builder("test.package", "getDeviceStateItem")
                .setParameters(requestParams)
                .build()

        val itemResponse =
            DeviceStateItemResponse(
                deviceStateItem =
                    DeviceStateItem(
                        key = "display/dark_ui_mode",
                        purpose = "purpose",
                        jsonValue = "value",
                    )
            )
        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenReturn(DeviceStateItemProviderExecutorResult(itemResponse))
        }
        val latch = CountDownLatch(1)
        doAnswer {
                latch.countDown()
                null
            }
            .whenever(mockCallback)
            .onResult(any())

        service.onExecuteFunction(
            request,
            "test.package",
            SigningInfo(),
            CancellationSignal(),
            mockCallback,
        )
        assertTrue("Callback timed out", latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS))

        verify(mockMetricsLogger)
            .logAppFunction(
                eq(DeviceStateAppFunctionType.GET_DEVICE_STATE.toMetricsId()),
                eq("test.package"),
                any(),
                eq(service.applicationContext),
                eq(listOf("display/dark_ui_mode")),
            )
    }

    @Test
    fun extractTargetKeys_getDeviceState_returnsKey() {
        val paramDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "display/dark_ui_mode")
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("getDeviceStateItemParams", paramDoc)
                .build()

        val keys =
            service.extractTargetKeys(DeviceStateAppFunctionType.GET_DEVICE_STATE, requestParams)

        assertThat(keys).containsExactly("display/dark_ui_mode")
    }

    @Test
    fun extractTargetKeys_getDeviceState_missingParams_returnsEmptyList() {
        val emptyParams = GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "").build()

        val keys =
            service.extractTargetKeys(DeviceStateAppFunctionType.GET_DEVICE_STATE, emptyParams)

        assertThat(keys).isEmpty()
    }

    @Test
    fun extractTargetKeys_getDeviceStateItems_returnsKeys() {
        val itemDoc1 =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "display/dark_ui_mode")
                .build()
        val itemDoc2 =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "sound/volume")
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("getDeviceStateItemsParams", itemDoc1, itemDoc2)
                .build()

        val keys =
            service.extractTargetKeys(
                DeviceStateAppFunctionType.GET_DEVICE_STATE_ITEMS,
                requestParams,
            )

        assertThat(keys).containsExactly("display/dark_ui_mode", "sound/volume").inOrder()
    }

    @Test
    fun extractTargetKeys_getDeviceStateScreens_returnsScreenKeys() {
        val screenDoc1 =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("screenKey", "display_settings")
                .build()
        val screenDoc2 =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("screenKey", "sound_settings")
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("getDeviceStateScreensParams", screenDoc1, screenDoc2)
                .build()

        val keys =
            service.extractTargetKeys(
                DeviceStateAppFunctionType.GET_DEVICE_STATE_SCREENS,
                requestParams,
            )

        assertThat(keys).containsExactly("display_settings", "sound_settings").inOrder()
    }

    @Test
    fun extractTargetKeys_setDeviceState_returnsKey() {
        val setterDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "display/dark_ui_mode")
                .setPropertyString("value", "true")
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("setDeviceStateItemParams", setterDoc)
                .build()

        val keys =
            service.extractTargetKeys(DeviceStateAppFunctionType.SET_DEVICE_STATE, requestParams)

        assertThat(keys).containsExactly("display/dark_ui_mode")
    }

    @Test
    fun extractTargetKeys_offsetNumericDeviceStateItemByValue_returnsKey() {
        val setterDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "volume/media")
                .setPropertyDouble("valueAdjustment", 1.0)
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("offsetNumericDeviceStateItemByValueParams", setterDoc)
                .build()

        val keys =
            service.extractTargetKeys(
                DeviceStateAppFunctionType.OFFSET_DEVICE_STATE_BY_VALUE,
                requestParams,
            )

        assertThat(keys).containsExactly("volume/media")
    }

    @Test
    fun extractTargetKeys_adjustNumericDeviceStateItemByPercentage_returnsKey() {
        val setterDoc =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyString("key", "display/brightness")
                .setPropertyLong("percentageAdjustment", 10L)
                .build()
        val requestParams =
            GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
                .setPropertyDocument("adjustNumericDeviceStateItemByPercentageParams", setterDoc)
                .build()

        val keys =
            service.extractTargetKeys(
                DeviceStateAppFunctionType.ADJUST_DEVICE_STATE_BY_PERCENTAGE,
                requestParams,
            )

        assertThat(keys).containsExactly("display/brightness")
    }

    @Test
    fun extractTargetKeys_nonTargetKeyFunctions_returnsEmptyList() {
        val params = GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "").build()

        assertThat(service.extractTargetKeys(DeviceStateAppFunctionType.GET_UNCATEGORIZED, params))
            .isEmpty()
        assertThat(service.extractTargetKeys(DeviceStateAppFunctionType.GET_STORAGE, params))
            .isEmpty()
        assertThat(service.extractTargetKeys(DeviceStateAppFunctionType.GET_METADATA, params))
            .isEmpty()
        assertThat(service.extractTargetKeys(DeviceStateAppFunctionType.GET_BATTERY, params))
            .isEmpty()
    }

    @Test
    fun onExecuteFunction_concurrentCalls_executesSequentially() {
        val request = createRequest(FUNCTION_GET_UNCATEGORIZED)

        val providerLatch = CountDownLatch(1)
        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenAnswer {
                    providerLatch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    DeviceStateProviderExecutorResult(emptyList())
                }
        }

        val callbackLatch1 = CountDownLatch(1)
        var response1: ExecuteAppFunctionResponse? = null
        service.onExecuteFunction(
            request,
            TEST_PACKAGE,
            SigningInfo(),
            CancellationSignal(),
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {
                    response1 = result
                    callbackLatch1.countDown()
                }

                override fun onError(error: AppFunctionException) {}
            },
        )

        // Send second request asynchronously
        val callbackLatch2 = CountDownLatch(1)
        var response2: ExecuteAppFunctionResponse? = null
        service.onExecuteFunction(
            request,
            TEST_PACKAGE,
            SigningInfo(),
            CancellationSignal(),
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {
                    response2 = result
                    callbackLatch2.countDown()
                }

                override fun onError(error: AppFunctionException) {}
            },
        )

        // Give the first call a tiny head start to acquire the lock
        Thread.sleep(50)
        providerLatch.countDown()

        callbackLatch1.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        callbackLatch2.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        assertThat(response1).isNotNull()
        assertThat(response2).isNotNull()
    }

    @Test
    fun onExecuteFunction_callAfterCompletion_isAccepted() {
        val request = createRequest(FUNCTION_GET_UNCATEGORIZED)

        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenReturn(DeviceStateProviderExecutorResult(emptyList()))
        }

        val result1 = executeFunction(request)
        assertThat(result1.response).isNotNull()

        val result2 = executeFunction(request)
        assertThat(result2.response).isNotNull()
    }

    @Test
    fun onExecuteFunction_concurrentCallsDifferentFunctions_executesSequentially() {
        val requestA = createRequest(FUNCTION_GET_UNCATEGORIZED)
        val requestB = createRequest(FUNCTION_GET_STORAGE)

        val providerLatch = CountDownLatch(1)
        runBlocking {
            whenever(
                    mockProvider.execute(
                        eq(DeviceStateAppFunctionType.GET_UNCATEGORIZED),
                        anyOrNull(),
                    )
                )
                .thenAnswer {
                    providerLatch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    DeviceStateProviderExecutorResult(emptyList())
                }
            whenever(mockProvider.execute(eq(DeviceStateAppFunctionType.GET_STORAGE), anyOrNull()))
                .thenReturn(DeviceStateProviderExecutorResult(emptyList()))
        }

        val callbackLatch1 = CountDownLatch(1)
        var response1: ExecuteAppFunctionResponse? = null
        service.onExecuteFunction(
            requestA,
            TEST_PACKAGE,
            SigningInfo(),
            CancellationSignal(),
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {
                    response1 = result
                    callbackLatch1.countDown()
                }

                override fun onError(error: AppFunctionException) {}
            },
        )

        val callbackLatch2 = CountDownLatch(1)
        var response2: ExecuteAppFunctionResponse? = null
        service.onExecuteFunction(
            requestB,
            TEST_PACKAGE,
            SigningInfo(),
            CancellationSignal(),
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {
                    response2 = result
                    callbackLatch2.countDown()
                }

                override fun onError(error: AppFunctionException) {}
            },
        )

        Thread.sleep(50)
        providerLatch.countDown()

        callbackLatch1.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        callbackLatch2.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        assertThat(response1).isNotNull()
        assertThat(response2).isNotNull()
    }

    @Test
    fun onExecuteFunction_executionTimeout_returnsError() {
        val request = createRequest(FUNCTION_GET_UNCATEGORIZED)

        // Override to a fast timeout for test
        (service as TestDeviceStateAppFunctionService).executionTimeoutMs = 1000L

        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenAnswer {
                    Thread.sleep(2000L) // Exceed timeout
                    DeviceStateProviderExecutorResult(emptyList())
                }
        }

        val latch = CountDownLatch(1)
        var errorReceived: AppFunctionException? = null
        service.onExecuteFunction(
            request,
            TEST_PACKAGE,
            SigningInfo(),
            CancellationSignal(),
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {}

                override fun onError(error: AppFunctionException) {
                    errorReceived = error
                    latch.countDown()
                }
            },
        )

        latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        assertThat(errorReceived).isNotNull()
        assertThat(errorReceived!!.errorCode).isEqualTo(AppFunctionException.ERROR_SYSTEM_ERROR)
    }

    @Test
    fun onExecuteFunction_cancellationSignalTriggered_cancelsJob() {
        val request = createRequest(FUNCTION_GET_UNCATEGORIZED)

        val providerLatch = CountDownLatch(1)
        val executionStartedLatch = CountDownLatch(1)
        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenAnswer {
                    executionStartedLatch.countDown()
                    providerLatch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    DeviceStateProviderExecutorResult(emptyList())
                }
        }

        val cancellationSignal = CancellationSignal()
        val callbackLatch = CountDownLatch(1)
        service.onExecuteFunction(
            request,
            TEST_PACKAGE,
            SigningInfo(),
            cancellationSignal,
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {}

                override fun onError(error: AppFunctionException) {
                    assertThat(error.errorCode).isEqualTo(AppFunctionException.ERROR_CANCELLED)
                    callbackLatch.countDown()
                }
            },
        )

        executionStartedLatch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        cancellationSignal.cancel()

        callbackLatch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenReturn(DeviceStateProviderExecutorResult(emptyList()))
        }

        val result = executeFunction(request)
        assertThat(result.response).isNotNull()
    }

    @Test
    fun onExecuteFunction_callAfterFailure_isAccepted() {
        val request = createRequest(FUNCTION_GET_UNCATEGORIZED)

        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenThrow(RuntimeException("Test failure"))
        }

        val result1 = executeFunction(request)
        assertThat(result1.error).isNotNull()

        runBlocking {
            whenever(mockProvider.execute(any<DeviceStateAppFunctionType>(), anyOrNull()))
                .thenReturn(DeviceStateProviderExecutorResult(emptyList()))
        }

        val result2 = executeFunction(request)
        assertThat(result2.response).isNotNull()
    }

    @Test
    fun englishContext_hasUSLocale() {
        val defaultService =
            object : AbstractDeviceStateAppFunctionService() {
                override val metricsLogger: AppFunctionMetricsLoggerInterface
                    get() = mockMetricsLogger

                fun getTestEnglishContext(): Context = englishContext

                init {
                    attachBaseContext(ApplicationProvider.getApplicationContext<Context>())
                    onCreate()
                }
            }
        val englishConfig = defaultService.getTestEnglishContext().resources.configuration
        assertThat(englishConfig.locales[0]).isEqualTo(Locale.US)
        assertThat(defaultService.deviceStateMetadataProviderExecutors).isNotEmpty()
        assertThat(defaultService.deviceStateItemProviderExecutors).isNotEmpty()
        assertThat(defaultService.deviceStateScreenProviderExecutors).isNotEmpty()
        assertThat(defaultService.deviceStateProviderExecutors).isNotEmpty()
    }

    private fun createRequest(functionId: String): ExecuteAppFunctionRequest {
        return ExecuteAppFunctionRequest.Builder(TEST_PACKAGE, functionId).build()
    }

    private fun executeFunction(
        request: ExecuteAppFunctionRequest,
        cancellationSignal: CancellationSignal = CancellationSignal(),
    ): TestExecutionResult {
        val latch = CountDownLatch(1)
        var response: ExecuteAppFunctionResponse? = null
        var error: AppFunctionException? = null

        service.onExecuteFunction(
            request,
            TEST_PACKAGE,
            SigningInfo(),
            cancellationSignal,
            object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                override fun onResult(result: ExecuteAppFunctionResponse) {
                    response = result
                    latch.countDown()
                }

                override fun onError(e: AppFunctionException) {
                    error = e
                    latch.countDown()
                }
            },
        )
        latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        return TestExecutionResult(response, error)
    }

    private data class TestExecutionResult(
        val response: ExecuteAppFunctionResponse?,
        val error: AppFunctionException?,
    )

    companion object {
        private const val TEST_PACKAGE = "test.package"
        private const val FUNCTION_INVALID = "invalidFunction"
        private const val FUNCTION_GET_UNCATEGORIZED = "getUncategorizedDeviceState"
        private const val FUNCTION_GET_STORAGE = "getStorageDeviceState"
        private const val LATCH_TIMEOUT_SECONDS = 20L

        private fun createDeviceStateContext(isDeviceLocked: Boolean): Context {
            val mockKeyguardManager = mock<KeyguardManager>()
            whenever(mockKeyguardManager.isDeviceLocked).thenReturn(isDeviceLocked)
            return object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
                override fun getSystemService(name: String): Any? =
                    if (name == KEYGUARD_SERVICE) mockKeyguardManager
                    else super.getSystemService(name)

                override fun getApplicationContext(): Context = this
            }
        }
    }
}
