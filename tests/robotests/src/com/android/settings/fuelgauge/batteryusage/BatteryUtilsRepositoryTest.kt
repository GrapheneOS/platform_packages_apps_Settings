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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class, FuelGaugeInternalApi::class)
class BatteryUtilsRepositoryTest {

    private val mMockBatteryUtilsDataSource = mock<BatteryUtilsDataSource>()
    private lateinit var context: Context
    private lateinit var repository: BatteryUtilsRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        repository = BatteryUtilsRepository(context, mMockBatteryUtilsDataSource)
    }

    @Test
    fun batteryDiffDataSinceLastFullCharge_delegatesToWrapper() = runTest {
        val fakeData = mock<BatteryDiffData>()
        whenever(mMockBatteryUtilsDataSource.getBatteryDiffDataSinceLastFullCharge()).doReturn(fakeData)

        val result = repository.batteryDiffDataSinceLastFullCharge.get()

        assertThat(result).isSameInstanceAs(fakeData)
        verify(mMockBatteryUtilsDataSource).getBatteryDiffDataSinceLastFullCharge()
    }

    @Test
    fun batteryDiffDataSinceLastFullCharge_usesCache() = runTest {
        val fakeData = mock<BatteryDiffData>()
        whenever(mMockBatteryUtilsDataSource.getBatteryDiffDataSinceLastFullCharge()).doReturn(fakeData)

        repository.batteryDiffDataSinceLastFullCharge.get()
        val result = repository.batteryDiffDataSinceLastFullCharge.get()

        assertThat(result).isSameInstanceAs(fakeData)
        verify(mMockBatteryUtilsDataSource, times(1)).getBatteryDiffDataSinceLastFullCharge()
    }

    @Test
    fun refreshPowerListBackground_delegatesToDataSource() {
        val result = repository.refreshPowerAllowlistBackend()

        verify(mMockBatteryUtilsDataSource).refreshPowerAllowlistBackend()
    }

    @Test
    fun refreshPowerListBackground_isLazy() {
        val result1 = repository.refreshPowerAllowlistBackend()
        val result2 = repository.refreshPowerAllowlistBackend()

        verify(mMockBatteryUtilsDataSource, times(1)).refreshPowerAllowlistBackend()
    }
}
