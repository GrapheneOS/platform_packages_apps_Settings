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

package com.android.settings.bluetooth.quicksettings.auracast_mic

import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import com.android.settings.flags.Flags
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@SmallTest
@RunWith(RobolectricTestRunner::class)
class AuracastMicTileReceiverTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var receiver: AuracastMicTileReceiver
    private lateinit var mockPackageManager: PackageManager

    @Before
    fun setUp() {
        context = spy(ApplicationProvider.getApplicationContext<Context>())
        receiver = spy(AuracastMicTileReceiver())
        mockPackageManager = mock(PackageManager::class.java)

        doReturn(mockPackageManager).whenever(context).packageManager
    }

    @Test
    @EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun onReceive_bootCompleted_invokesCheckAndToggle() {
        doReturn(null).whenever(context).getSystemService(Context.BLUETOOTH_SERVICE)
        val expectedComponent = ComponentName(context, AuracastMicTileService::class.java)
        doReturn(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            .whenever(mockPackageManager)
            .getComponentEnabledSetting(eq(expectedComponent))

        val intent = Intent(Intent.ACTION_BOOT_COMPLETED)
        receiver.onReceive(context, intent)
        verify(mockPackageManager)
            .setComponentEnabledSetting(
                eq(expectedComponent),
                eq(PackageManager.COMPONENT_ENABLED_STATE_DISABLED),
                any(),
            )
    }

    @Test
    @EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun onReceive_myPackageReplaced_invokesCheckAndToggle() {
        doReturn(null).whenever(context).getSystemService(Context.BLUETOOTH_SERVICE)
        val expectedComponent = ComponentName(context, AuracastMicTileService::class.java)
        doReturn(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            .whenever(mockPackageManager)
            .getComponentEnabledSetting(eq(expectedComponent))

        val intent = Intent(Intent.ACTION_MY_PACKAGE_REPLACED)
        receiver.onReceive(context, intent)
        verify(mockPackageManager)
            .setComponentEnabledSetting(
                eq(expectedComponent),
                eq(PackageManager.COMPONENT_ENABLED_STATE_DISABLED),
                any(),
            )
    }

    @Test
    @EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun onReceive_btStateChanged_invokesCheckAndToggle() {
        doReturn(null).whenever(context).getSystemService(Context.BLUETOOTH_SERVICE)
        val expectedComponent = ComponentName(context, AuracastMicTileService::class.java)
        doReturn(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            .whenever(mockPackageManager)
            .getComponentEnabledSetting(eq(expectedComponent))

        val intent = Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
        receiver.onReceive(context, intent)
        verify(mockPackageManager)
            .setComponentEnabledSetting(
                eq(expectedComponent),
                eq(PackageManager.COMPONENT_ENABLED_STATE_DISABLED),
                any(),
            )
    }

    @Test
    @EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun onReceive_unrelatedAction_doesNotInvokeCheckAndToggle() {
        val intent = Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        receiver.onReceive(context, intent)
        verify(mockPackageManager, never()).setComponentEnabledSetting(any(), any(), any())
    }

    @Test
    @DisableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun checkAndToggleTileService_flagDisabled_disablesTileService() {
        val expectedComponent = ComponentName(context, AuracastMicTileService::class.java)
        doReturn(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            .whenever(mockPackageManager)
            .getComponentEnabledSetting(eq(expectedComponent))

        receiver.checkAndToggleTileService(context)

        verify(mockPackageManager)
            .setComponentEnabledSetting(
                eq(expectedComponent),
                eq(PackageManager.COMPONENT_ENABLED_STATE_DISABLED),
                eq(PackageManager.DONT_KILL_APP),
            )
    }

    @Test
    @DisableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun checkAndToggleTileService_flagDisabled_alreadyDisabled_noOp() {
        val expectedComponent = ComponentName(context, AuracastMicTileService::class.java)
        doReturn(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            .whenever(mockPackageManager)
            .getComponentEnabledSetting(eq(expectedComponent))

        receiver.checkAndToggleTileService(context)

        verify(mockPackageManager, never()).setComponentEnabledSetting(any(), any(), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun checkAndToggleTileService_bluetoothManagerNull_disablesTileService() {
        doReturn(null).whenever(context).getSystemService(Context.BLUETOOTH_SERVICE)
        val expectedComponent = ComponentName(context, AuracastMicTileService::class.java)
        doReturn(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            .whenever(mockPackageManager)
            .getComponentEnabledSetting(eq(expectedComponent))

        receiver.checkAndToggleTileService(context)

        verify(mockPackageManager)
            .setComponentEnabledSetting(
                eq(expectedComponent),
                eq(PackageManager.COMPONENT_ENABLED_STATE_DISABLED),
                eq(PackageManager.DONT_KILL_APP),
            )
    }

    @Test
    @EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
    fun checkAndToggleTileService_withRealAdapter_executesWithoutCrashing() {
        // Run with the real system BluetoothAdapter (or null if device has no hardware)
        // This ensures the end-to-end support check executes cleanly without throwing exceptions.
        receiver.checkAndToggleTileService(context)
    }
}
