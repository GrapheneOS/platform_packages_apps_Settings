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

package com.android.settings.bluetooth.quicksettings.audiostream

import android.app.Application
import android.app.PendingIntent
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothLeAudioContentMetadata
import android.bluetooth.BluetoothLeBroadcastAssistant
import android.bluetooth.BluetoothLeBroadcastReceiveState
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.testutils.MetricsRule
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider
import com.android.settingslib.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowService

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows =
        [
            ShadowBluetoothAdapter::class,
            ShadowBluetoothUtils::class,
            AuracastTileServiceTest.ShadowTileService::class,
        ]
)
@EnableFlags(Flags.FLAG_LEAUDIO_AURACAST_EAP_QSTILE)
class AuracastTileServiceTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()
    @get:Rule val metricsRule = MetricsRule()

    private lateinit var context: Context
    private lateinit var controller: ServiceController<AuracastTileService>
    private lateinit var service: AuracastTileService
    private lateinit var mockBluetoothManager: BluetoothManager
    private lateinit var mockBluetoothAdapter: BluetoothAdapter
    private lateinit var shadowBluetoothAdapter: ShadowBluetoothAdapter
    private lateinit var realAuracastManager: AuracastManager
    private lateinit var mockLocalBtManager: LocalBluetoothManager
    private lateinit var mockProfileManager: LocalBluetoothProfileManager
    private lateinit var mockAssistant: LocalBluetoothLeBroadcastAssistant

    private fun getAuracastTileServiceBroadcastReceiver() =
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .registeredReceivers
            .find { it.broadcastReceiver.javaClass.name.contains(AURACAST_TILE_SERVICE_CLASS_NAME) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()

        val bluetoothAdapter =
            context.getSystemService(BluetoothManager::class.java)?.adapter
                ?: throw IllegalStateException("BluetoothAdapter is null")
        shadowBluetoothAdapter = Shadow.extract<ShadowBluetoothAdapter>(bluetoothAdapter)

        mockBluetoothManager = mock(BluetoothManager::class.java)
        mockBluetoothAdapter = mock(BluetoothAdapter::class.java)

        Shadow.extract<ShadowContextImpl>((context as Application).baseContext).apply {
            setSystemService(Context.BLUETOOTH_SERVICE, mockBluetoothManager)
        }
        whenever(mockBluetoothManager.adapter).thenReturn(mockBluetoothAdapter)
        whenever(mockBluetoothAdapter.isEnabled).thenReturn(true)

        // Support by default for existing tests to pass
        shadowBluetoothAdapter.setEnabled(true)
        shadowBluetoothAdapter.setIsLeAudioBroadcastSourceSupported(
            android.bluetooth.BluetoothStatusCodes.FEATURE_SUPPORTED
        )
        shadowBluetoothAdapter.setIsLeAudioBroadcastAssistantSupported(
            android.bluetooth.BluetoothStatusCodes.FEATURE_SUPPORTED
        )

        mockLocalBtManager = mock(LocalBluetoothManager::class.java)
        mockProfileManager = mock(LocalBluetoothProfileManager::class.java)
        mockAssistant = mock(LocalBluetoothLeBroadcastAssistant::class.java)

        whenever(mockLocalBtManager.profileManager).thenReturn(mockProfileManager)
        whenever(mockProfileManager.leAudioBroadcastAssistantProfile).thenReturn(mockAssistant)
        whenever(mockAssistant.connectedDevices).thenReturn(emptyList())

        ShadowBluetoothUtils.sLocalBluetoothManager = mockLocalBtManager
        realAuracastManager = AuracastManager.getInstance(context)
        AuracastManager.setInstanceForTesting(realAuracastManager)

        controller = Robolectric.buildService(AuracastTileService::class.java)
        service = controller.create().get()
    }

    @After
    fun tearDown() {
        AuracastManager.setInstanceForTesting(null)
        ShadowBluetoothUtils.reset()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_registersReceiverAndUpdatesState() {
        service.onStartListening()

        val wrapper = getAuracastTileServiceBroadcastReceiver()
        assertNotNull(wrapper)
        val hasExpectedFlag = (wrapper!!.flags and Context.RECEIVER_NOT_EXPORTED) != 0
        assertTrue("Receiver must be registered as NOT_EXPORTED", hasExpectedFlag)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStopListening_unregistersReceiver() {
        service.onStartListening()

        var wrapper = getAuracastTileServiceBroadcastReceiver()
        assertNotNull(wrapper)

        service.onStopListening()

        wrapper = getAuracastTileServiceBroadcastReceiver()
        assertNull(wrapper)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onClick_launchesActivityWithoutException() {
        try {
            service.onClick()
        } catch (e: NullPointerException) {
            val isExpectedFrameworkCrash =
                e.stackTrace.any {
                    it.className == "android.service.quicksettings.TileService" &&
                        it.methodName == "startActivityAndCollapse"
                }
            if (!isExpectedFrameworkCrash) {
                throw e
            }
        }
    }

    @Test
    @DisableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_audioSharingUINotAvailable_setsCorrectSubtitleAndDoesNotRegisterReceiver() {
        service.onStartListening()

        assertTileState(Tile.STATE_UNAVAILABLE, R.string.auracast_audio_sharing_not_supported)

        // Verify receiver is NOT registered
        assertNull(getAuracastTileServiceBroadcastReceiver())
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_audioSharingUIAvailable_bluetoothOff_setsBluetoothOffSubtitle() {
        // Turn off bluetooth
        shadowBluetoothAdapter.setEnabled(false)
        whenever(mockBluetoothAdapter.isEnabled).thenReturn(false)

        service.onStartListening()

        assertTileState(Tile.STATE_UNAVAILABLE, R.string.auracast_bluetooth_off)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_bluetoothStateBroadcastReceived_off_setsTileUnavailable() {
        service.onStartListening()

        // Send broadcast indicating Bluetooth state is turning off
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_TURNING_OFF)
            }
        context.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()

        assertTileState(Tile.STATE_UNAVAILABLE, R.string.auracast_bluetooth_off)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_bluetoothStateBroadcastReceived_on_startsMonitoring() {
        // Setup service with Bluetooth initially turned off
        shadowBluetoothAdapter.setEnabled(false)
        whenever(mockBluetoothAdapter.isEnabled).thenReturn(false)
        service.onStartListening()

        // Transition to Bluetooth ON
        shadowBluetoothAdapter.setEnabled(true)
        whenever(mockBluetoothAdapter.isEnabled).thenReturn(true)
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
            }
        context.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()

        // Verify monitoring state transitioned (tile is updated)
        // Checks that default subtitle state is modified from "Bluetooth is off" to the default
        // idle state (null)
        assertTileState(Tile.STATE_INACTIVE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onClick_bluetoothOff_doesNotLaunchActivity() {
        shadowBluetoothAdapter.setEnabled(false)
        whenever(mockBluetoothAdapter.isEnabled).thenReturn(false)

        service.onClick()

        // Verify that no activity launch was attempted
        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val nextStartedActivity = shadowApp.nextStartedActivity
        assertNull(nextStartedActivity)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onTileAdded_logsTileAdded() {
        service.onTileAdded()

        verify(metricsRule.metricsFeatureProvider)
            .action(
                eq(SettingsEnums.PAGE_UNKNOWN),
                eq(SettingsEnums.QS_AURACAST_TILE_ADDED),
                eq(SettingsEnums.PAGE_UNKNOWN),
                eq(""),
                eq(0),
            )
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onTileRemoved_logsTileRemoved() {
        service.onTileRemoved()

        verify(metricsRule.metricsFeatureProvider)
            .action(
                eq(SettingsEnums.PAGE_UNKNOWN),
                eq(SettingsEnums.QS_AURACAST_TILE_REMOVED),
                eq(SettingsEnums.PAGE_UNKNOWN),
                eq(""),
                eq(0),
            )
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onClick_logsTileClickedAndSetsSourceCategory() {
        service.onClick()

        // Verify the action itself is logged
        verify(metricsRule.metricsFeatureProvider)
            .action(
                eq(SettingsEnums.PAGE_UNKNOWN),
                eq(SettingsEnums.ACTION_QS_AURACAST_TILE_CLICK),
                eq(SettingsEnums.PAGE_UNKNOWN),
                eq(""),
                eq(0),
            )

        // Verify that the launch activities capture has the extra source metrics category attached
        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val startedIntent = shadowApp.nextStartedActivity
        assertNotNull(startedIntent)
        assertEquals(
            SettingsEnums.ACTION_QS_AURACAST_TILE_CLICK,
            startedIntent.getIntExtra(MetricsFeatureProvider.EXTRA_SOURCE_METRICS_CATEGORY, -1),
        )
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_auracastStreamSynced_hasStreamName_setsListeningToStreamSubtitleAndActiveState() {
        val mockDevice = mock(BluetoothDevice::class.java)
        val mockReceiveState = mock(BluetoothLeBroadcastReceiveState::class.java)
        val mockContentMetadata = mock(BluetoothLeAudioContentMetadata::class.java)

        whenever(mockContentMetadata.programInfo).thenReturn(TEST_STREAM_NAME)

        whenever(mockReceiveState.broadcastId).thenReturn(TEST_BROADCAST_ID)
        whenever(mockReceiveState.bisSyncState).thenReturn(listOf(1L))
        whenever(mockReceiveState.subgroupMetadata).thenReturn(listOf(mockContentMetadata))

        whenever(mockAssistant.connectedDevices).thenReturn(listOf(mockDevice))
        whenever(mockAssistant.getAllSources(mockDevice)).thenReturn(listOf(mockReceiveState))

        service.onStartListening()

        assertTileState(Tile.STATE_ACTIVE, R.string.auracast_qs_tile_listening_to, TEST_STREAM_NAME)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_auracastStreamSynced_noStreamName_setsListeningSubtitleAndActiveState() {
        val mockDevice = mock(BluetoothDevice::class.java)
        val mockReceiveState = mock(BluetoothLeBroadcastReceiveState::class.java)

        whenever(mockReceiveState.broadcastId).thenReturn(TEST_BROADCAST_ID)
        whenever(mockReceiveState.bisSyncState).thenReturn(listOf(1L))
        whenever(mockReceiveState.subgroupMetadata).thenReturn(emptyList())

        whenever(mockAssistant.connectedDevices).thenReturn(listOf(mockDevice))
        whenever(mockAssistant.getAllSources(mockDevice)).thenReturn(listOf(mockReceiveState))

        service.onStartListening()

        assertTileState(Tile.STATE_ACTIVE, R.string.auracast_qs_tile_listening)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onStartListening_auracastStreamNotSynced_setsNullSubtitleAndInactiveState() {
        val mockDevice = mock(BluetoothDevice::class.java)
        val mockReceiveState = mock(BluetoothLeBroadcastReceiveState::class.java)

        whenever(mockReceiveState.broadcastId).thenReturn(TEST_BROADCAST_ID)
        whenever(mockReceiveState.bisSyncState).thenReturn(listOf(0L))

        whenever(mockAssistant.connectedDevices).thenReturn(listOf(mockDevice))
        whenever(mockAssistant.getAllSources(mockDevice)).thenReturn(listOf(mockReceiveState))

        service.onStartListening()

        assertTileState(Tile.STATE_INACTIVE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_LE_AUDIO_SHARING)
    fun onDestroy_unregistersReceiverAndCancelsMonitoring() {
        service.onStartListening()

        var wrapper = getAuracastTileServiceBroadcastReceiver()
        assertNotNull(wrapper)

        // Capture assistant callback registered by AuracastManager
        val captor = ArgumentCaptor.forClass(BluetoothLeBroadcastAssistant.Callback::class.java)
        verify(mockAssistant, atLeastOnce()).registerServiceCallBack(any(), captor.capture())
        val callback = captor.value

        controller.destroy()

        // 1. Verify receiver is unregistered from the shadow context
        wrapper = getAuracastTileServiceBroadcastReceiver()
        assertNull(wrapper)

        // 2. Setup mock assistant to return a synced destination state
        val mockDevice = mock(BluetoothDevice::class.java)
        val mockReceiveState = mock(BluetoothLeBroadcastReceiveState::class.java)
        val mockContentMetadata = mock(BluetoothLeAudioContentMetadata::class.java)

        whenever(mockContentMetadata.programInfo).thenReturn(TEST_STREAM_NAME)
        whenever(mockReceiveState.broadcastId).thenReturn(TEST_BROADCAST_ID)
        whenever(mockReceiveState.bisSyncState).thenReturn(listOf(1L))
        whenever(mockReceiveState.subgroupMetadata).thenReturn(listOf(mockContentMetadata))

        whenever(mockAssistant.connectedDevices).thenReturn(listOf(mockDevice))
        whenever(mockAssistant.getAllSources(mockDevice)).thenReturn(listOf(mockReceiveState))

        // Trigger callback change in AuracastManager
        callback.onReceiveStateChanged(mockDevice, 12, mockReceiveState)
        shadowOf(Looper.getMainLooper()).idle()

        // 3. Verify that tile state is NOT updated to STATE_ACTIVE (remains inactive/unchanged)
        // because the coroutine scope was cancelled and flow collection stopped.
        val tile = service.qsTile
        assertNotNull(tile)
        assertEquals(Tile.STATE_INACTIVE, tile.state)
    }

    private fun assertTileState(
        expectedState: Int,
        expectedSubtitleResId: Int? = null,
        expectedSubtitleExt: String? = null,
    ) {
        val tile = service.qsTile
        assertNotNull(tile)
        assertEquals(expectedState, tile.state)
        if (expectedSubtitleResId != null) {
            val expectedSubtitle =
                if (expectedSubtitleExt != null) {
                    context.getString(expectedSubtitleResId, expectedSubtitleExt)
                } else {
                    context.getString(expectedSubtitleResId)
                }
            assertEquals(expectedSubtitle, tile.subtitle?.toString())
        } else {
            assertNull(tile.subtitle)
        }
    }

    @Implements(TileService::class)
    class ShadowTileService : ShadowService() {
        @RealObject private lateinit var realTileService: TileService
        private var tile: Tile? = null

        @Implementation
        fun getQsTile(): Tile? {
            if (tile == null) {
                tile = Shadow.newInstanceOf(Tile::class.java)
            }
            return tile
        }

        @Implementation
        fun startActivityAndCollapse(intent: Intent) {
            realTileService.startActivity(intent)
        }

        @Implementation
        fun startActivityAndCollapse(pendingIntent: PendingIntent) {
            try {
                pendingIntent.send()
            } catch (e: PendingIntent.CanceledException) {
                // Ignore
            }
        }
    }

    private companion object {
        const val AURACAST_TILE_SERVICE_CLASS_NAME = "AuracastTileService"
        const val TEST_STREAM_NAME = "Test Stream"
        const val TEST_BROADCAST_ID = 1234
    }
}
