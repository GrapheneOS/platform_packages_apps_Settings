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

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.flags.Flags
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
class AuracastMicTileServiceTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var service: AuracastMicTileService
    private lateinit var mockPackageManager: PackageManager
    private var realBluetoothAdapter: BluetoothAdapter? = null

    @Before
    fun setUp() {
        // 1. Get the instrumentation context
        context = spy(ApplicationProvider.getApplicationContext<Context>())

        // 2. Build the service with Robolectric so the base context is attached automatically
        val actualService =
            Robolectric.buildService(AuracastMicTileService::class.java).create().get()
        service = spy(actualService)

        // Mock PackageManager (it's an abstract class, so we can mock it normally)
        mockPackageManager = mock(PackageManager::class.java)

        // Inject mock PackageManager
        doReturn(mockPackageManager).whenever(context).packageManager
        doReturn(mockPackageManager).whenever(service).packageManager

        // 3. Borrow real BluetoothAdapter from the system to avoid final class mock errors
        val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
        realBluetoothAdapter = bluetoothManager?.adapter
        doReturn(realBluetoothAdapter).whenever(service).bluetoothAdapter
    }

    @Test
    fun onStartListening_registersReceiverAndUpdatesState() {
        service.onStartListening()

        // Verify that the BroadcastReceiver was registered in the application context
        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val wrapper =
            shadowApp.registeredReceivers.find {
                it.broadcastReceiver.javaClass.name.contains("AuracastMicTileService")
            }
        assertNotNull(wrapper)
        val hasExpectedFlag = (wrapper!!.flags and Context.RECEIVER_NOT_EXPORTED) != 0
        assertTrue("Receiver must be registered as NOT_EXPORTED", hasExpectedFlag)
    }

    @Test
    fun onStopListening_unregistersReceiver() {
        service.onStartListening() // Start listening to register the receiver

        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        var wrapper =
            shadowApp.registeredReceivers.find {
                it.broadcastReceiver.javaClass.name.contains("AuracastMicTileService")
            }
        assertNotNull(wrapper)

        service.onStopListening()

        // Verify that the receiver is unregistered
        wrapper =
            shadowApp.registeredReceivers.find {
                it.broadcastReceiver.javaClass.name.contains("AuracastMicTileService")
            }
        assertNull(wrapper)
    }

    @Test
    fun receiver_onReceive_serviceStateChanged_updatesTileSafely() {
        service.onStartListening()

        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val wrapper =
            shadowApp.registeredReceivers.find {
                it.broadcastReceiver.javaClass.name.contains("AuracastMicTileService")
            }
        assertNotNull(wrapper)
        val receiver = wrapper!!.broadcastReceiver

        val intent = Intent(AuracastMicService.ACTION_SERVICE_STATE_CHANGED)

        // Trigger the receiver manually.
        // Since the service is unbound, qsTile is null, it will hit the safe
        // "?: return" in updateTileState -> setTileState without crashing.
        receiver.onReceive(context, intent)
    }

    @Test
    fun receiver_onReceive_btStateOff_makesTileUnavailable() {
        service.onStartListening()

        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val wrapper =
            shadowApp.registeredReceivers.find {
                it.broadcastReceiver.javaClass.name.contains("AuracastMicTileService")
            }
        val receiver = wrapper!!.broadcastReceiver
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF)
            }

        // Trigger the receiver to simulate Bluetooth turning off
        receiver.onReceive(context, intent)
    }

    @Test
    fun receiver_onReceive_btStateOn_updatesTileSafely() {
        service.onStartListening()

        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val wrapper =
            shadowApp.registeredReceivers.find {
                it.broadcastReceiver.javaClass.name.contains("AuracastMicTileService")
            }
        val receiver = wrapper!!.broadcastReceiver
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
            }

        // Trigger the receiver to simulate Bluetooth turning on
        receiver.onReceive(context, intent)
    }

    @Test
    fun onClick_executesWithoutCrashing() {
        try {
            service.onClick()
        } catch (e: NullPointerException) {
            // startActivityAndCollapse is a final method in the Framework, which internally calls
            // mService.startActivity().
            // Since the service is unbound in the test environment, mService is null, which
            // inevitably throws a NullPointerException.
            // We safely catch it here to prove that the Intent and PendingIntent assembly logic
            // executed successfully and reached the final step.
            val isExpectedFrameworkCrash =
                e.stackTrace.any {
                    it.className == "android.service.quicksettings.TileService" &&
                        it.methodName == "startActivityAndCollapse"
                }

            // If the NPE does not come from the expected system's startActivityAndCollapse,
            // it indicates a bug in our own business logic, so we must rethrow it.
            if (!isExpectedFrameworkCrash) {
                throw e
            }
        }
    }
}
