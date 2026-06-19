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

package com.android.settings.fuelgauge.batteryusage

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import android.content.pm.UserInfo
import android.os.UserManager
import kotlin.time.Duration.Companion.milliseconds
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.android.settingslib.fuelgauge.PowerAllowlistBackend
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
@Config(shadows = [
    BatteryUtilsDataSourceTest.ShadowDataProcessManager::class,
    BatteryUtilsDataSourceTest.ShadowDataProcessor::class
])
class BatteryUtilsDataSourceTest {

    private val mockUserManager = mock<UserManager>()

    private lateinit var context: Context
    private lateinit var wrapper: BatteryUtilsDataSource

    @Before
    fun setUp() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        context = spy(baseContext)

        context.stub {
            on { getSystemService(UserManager::class.java) } doReturn mockUserManager
        }

        val mainUser = UserInfo(0, "Main", 0)
        whenever(mockUserManager.aliveUsers).doReturn(listOf(mainUser))

        wrapper = BatteryUtilsDataSource(context)
        ShadowDataProcessManager.reset()
        ShadowDataProcessor.reset()
    }

    @After
    fun tearDown() {
        ShadowDataProcessManager.reset()
        ShadowDataProcessor.reset()
    }

    @Test
    fun getBatteryDiffDataSinceLastFullCharge_successFlow_returnsExpectedData() = runTest {
        val fakeBatteryLevelData = BatteryLevelData(mapOf(1000L to 100, 2000L to 90))
        val fakeBatteryDiffDataMap = mapOf(1000L to mock<BatteryDiffData>())
        val expectedBatteryDiffData = mock<BatteryDiffData>()

        val fakeBatteryUsageMap = mapOf(
            BatteryChartViewModel.SELECTED_INDEX_ALL to mapOf(
                BatteryChartViewModel.SELECTED_INDEX_ALL to expectedBatteryDiffData
            )
        )

        ShadowDataProcessManager.fakeBatteryLevelData = fakeBatteryLevelData
        ShadowDataProcessor.fakeBatteryUsageMap = fakeBatteryUsageMap

        // Launch in async because it suspends waiting for callback
        val job = async { wrapper.getBatteryDiffDataSinceLastFullCharge() }

        // Yield execution to allow job to start and suspend
        delay(50.milliseconds)

        // Verify it is suspended and has registered callback
        assertThat(ShadowDataProcessManager.callbackToTrigger).isNotNull()

        // Trigger callback
        ShadowDataProcessManager.callbackToTrigger?.onBatteryDiffDataMapLoaded(fakeBatteryDiffDataMap)

        val result = job.await()

        assertThat(result).isSameInstanceAs(expectedBatteryDiffData)
        assertThat(ShadowDataProcessor.capturedBatteryDiffDataMap).isSameInstanceAs(fakeBatteryDiffDataMap)
        assertThat(ShadowDataProcessor.capturedBatteryLevelData).isSameInstanceAs(fakeBatteryLevelData)
    }

    @Test
    fun getBatteryDiffDataSinceLastFullCharge_batteryLevelDataNull_returnsNull() = runTest {
        val fakeBatteryDiffDataMap = mapOf(1000L to mock<BatteryDiffData>())

        ShadowDataProcessManager.fakeBatteryLevelData = null
        // Even if callback returns data, it should return null because batteryLevelData was null

        val job = async { wrapper.getBatteryDiffDataSinceLastFullCharge() }
        delay(50.milliseconds)

        assertThat(ShadowDataProcessManager.callbackToTrigger).isNotNull()
        ShadowDataProcessManager.callbackToTrigger?.onBatteryDiffDataMapLoaded(fakeBatteryDiffDataMap)

        val result = job.await()

        assertThat(result).isNull()
    }

    @Test
    fun getBatteryDiffDataSinceLastFullCharge_callbackReturnsNull_returnsNull() = runTest {
        val fakeBatteryLevelData = BatteryLevelData(mapOf(1000L to 100, 2000L to 90))

        ShadowDataProcessManager.fakeBatteryLevelData = fakeBatteryLevelData

        val job = async { wrapper.getBatteryDiffDataSinceLastFullCharge() }
        delay(50.milliseconds)

        assertThat(ShadowDataProcessManager.callbackToTrigger).isNotNull()
        ShadowDataProcessManager.callbackToTrigger?.onBatteryDiffDataMapLoaded(null)

        val result = job.await()

        assertThat(result).isNull()
    }

    @Test
    fun getBatteryDiffDataSinceLastFullCharge_generateMapReturnsNull_returnsNull() = runTest {
        val fakeBatteryLevelData = BatteryLevelData(mapOf(1000L to 100, 2000L to 90))
        val fakeBatteryDiffDataMap = mapOf(1000L to mock<BatteryDiffData>())

        ShadowDataProcessManager.fakeBatteryLevelData = fakeBatteryLevelData
        ShadowDataProcessor.fakeBatteryUsageMap = null // returns null

        val job = async { wrapper.getBatteryDiffDataSinceLastFullCharge() }
        delay(50.milliseconds)

        assertThat(ShadowDataProcessManager.callbackToTrigger).isNotNull()
        ShadowDataProcessManager.callbackToTrigger?.onBatteryDiffDataMapLoaded(fakeBatteryDiffDataMap)

        val result = job.await()

        assertThat(result).isNull()
    }

    @Test
    @Config(shadows = [ShadowPowerAllowlistBackend::class])
    fun refreshPowerAllowlistBackend_callsRefreshList() {
        val mockBackend = mock<PowerAllowlistBackend>()
        ShadowPowerAllowlistBackend.mockInstance = mockBackend

        wrapper.refreshPowerAllowlistBackend()

        verify(mockBackend).refreshList()
    }


    @Implements(DataProcessManager::class)
    class ShadowDataProcessManager {
        companion object {
            var fakeBatteryLevelData: BatteryLevelData? = null
            var callbackToTrigger: DataProcessManager.OnBatteryDiffDataMapLoadedListener? = null

            fun reset() {
                fakeBatteryLevelData = null
                callbackToTrigger = null
            }

            @Implementation
            @JvmStatic
            @JvmName("getBatteryLevelData")
            internal fun getBatteryLevelData(
                context: Context,
                lifecycle: Lifecycle?,
                userIdsSeries: UserIdsSeries,
                isFromPeriodJob: Boolean,
                onBatteryUsageMapLoadedListener: DataProcessManager.OnBatteryDiffDataMapLoadedListener
            ): BatteryLevelData? {
                callbackToTrigger = onBatteryUsageMapLoadedListener
                return fakeBatteryLevelData
            }
        }
    }

    @Implements(DataProcessor::class)
    class ShadowDataProcessor {
        companion object {
            var fakeBatteryUsageMap: Map<Int, Map<Int, BatteryDiffData>>? = null
            var capturedBatteryDiffDataMap: Map<Long, BatteryDiffData>? = null
            var capturedBatteryLevelData: BatteryLevelData? = null

            fun reset() {
                fakeBatteryUsageMap = null
                capturedBatteryDiffDataMap = null
                capturedBatteryLevelData = null
            }

            @Implementation
            @JvmStatic
            fun generateBatteryUsageMap(
                context: Context,
                batteryDiffDataMap: Map<Long, BatteryDiffData>,
                batteryLevelData: BatteryLevelData?
            ): Map<Int, Map<Int, BatteryDiffData>>? {
                capturedBatteryDiffDataMap = batteryDiffDataMap
                capturedBatteryLevelData = batteryLevelData
                return fakeBatteryUsageMap
            }
        }
    }

    @Implements(PowerAllowlistBackend::class)
    class ShadowPowerAllowlistBackend {
        companion object {
            var mockInstance: PowerAllowlistBackend? = null

            @Implementation
            @JvmStatic
            fun getInstance(context: Context): PowerAllowlistBackend {
                return mockInstance ?: mock()
            }
        }
    }
}
