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

package com.android.settings

import android.content.Context
import android.content.Intent
import android.net.TetheringManager
import android.os.BatteryManager
import android.os.Looper
import android.os.OutcomeReceiver
import android.service.notification.ZenModeConfig
import android.service.settings.preferences.MetadataRequest
import android.service.settings.preferences.MetadataResult
import android.view.contentcapture.IContentCaptureManager
import androidx.test.core.app.ApplicationProvider
import com.android.internal.os.IResultReceiver
import com.android.settings.overlay.FeatureFactory
import com.android.settings.overlay.FeatureFactoryImpl
import com.android.settings.testutils.shadow.ShadowAccountManager
import com.android.settings.testutils.shadow.ShadowConnectivityManager
import com.android.settings.testutils.shadow.ShadowNotificationManager
import com.android.settings.wifi.factory.WifiFeatureProvider
import com.android.settings.wifi.repository.SavedNetworkRepository
import com.android.settingslib.metadata.PreferenceScreenRegistry
import com.android.settingslib.service.SettingsPreferenceService
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowServiceManager
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows =
        [
            ShadowConnectivityManager::class,
            SettingsPreferenceServiceRoboTest.ShadowTetheringManager::class,
            ShadowNotificationManager::class,
            ShadowAccountManager::class,
        ]
)
class SettingsPreferenceServiceRoboTest {

    private lateinit var context: Context
    private lateinit var service: SettingsPreferenceService

    @Before
    fun setUp() {
        ShadowLog.stream = System.out
        context = ApplicationProvider.getApplicationContext()
        // Mock ContentCaptureManager service to avoid 5-second delay in
        // MoreSecurityPrivacyScreenApi
        val mockContentCapture = Mockito.mock(IContentCaptureManager::class.java)
        Mockito.doAnswer { invocation ->
                val receiver = invocation.arguments[0] as IResultReceiver
                try {
                    receiver.send(0, null)
                } catch (e: android.os.RemoteException) {
                    // ignore
                }
                null
            }
            .`when`(mockContentCapture)
            .getServiceSettingsActivity(Mockito.any())

        ShadowServiceManager.addBinderService(
            Context.CONTENT_CAPTURE_MANAGER_SERVICE,
            IContentCaptureManager::class.java,
            mockContentCapture,
        )
        val testFactory = TestFeatureFactory()
        FeatureFactory.setFactory(context, testFactory)
        val snm =
            Shadow.extract(context.getSystemService(Context.NOTIFICATION_SERVICE))
                as ShadowNotificationManager
        snm.setNotificationPolicyAccessGrantedForPackage(context.packageName)
        snm.setNotificationPolicyAccessGranted(true)
        val config = ZenModeConfig()
        snm.setZenModeConfig(config)
        context.sendStickyBroadcast(batteryIntent)
        // Verify real production screens are successfully registered
        assertThat(PreferenceScreenRegistry.apiPreferenceScreenFactories.size).isGreaterThan(0)
        assertThat(PreferenceScreenRegistry.uiPreferenceScreenFactories.size).isGreaterThan(0)

        val controller = Robolectric.buildService(SettingsPreferenceService::class.java)
        service = controller.create().get()
    }

    @After
    fun tearDown() {
        context.removeStickyBroadcast(batteryIntent)
    }

    @Test(timeout = 30000)
    fun onGetAllPreferenceMetadata_processesRealApplicationData() {
        val latch = CountDownLatch(1)
        var actualResult: MetadataResult? = null

        service.onGetAllPreferenceMetadata(
            MetadataRequest.Builder().build(),
            object : OutcomeReceiver<MetadataResult, Exception> {
                override fun onResult(result: MetadataResult) {
                    actualResult = result
                    latch.countDown()
                }

                override fun onError(error: Exception) {
                    latch.countDown()
                }
            },
        )

        // Constructing all production screens on the host might take some time.
        // We wait for the background thread to complete while allowing the main looper to progress
        // and actively advancing virtual time while yielding real CPU to background dispatchers.
        while (latch.count > 0) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertThat(actualResult).isNotNull()
        assertThat(actualResult!!.resultCode).isEqualTo(MetadataResult.RESULT_OK)
        assertThat(actualResult.metadataList).isNotEmpty()
    }

    @Implements(TetheringManager::class)
    class ShadowTetheringManager {
        private val emptyArray = arrayOf<String>()

        @Implementation fun isTetheringSupported(): Boolean = false

        @Implementation fun getTetherableBluetoothRegexs(): Array<String> = emptyArray

        @Implementation fun getTetherableWifiRegexs(): Array<String> = emptyArray

        @Implementation fun getTetherableUsbRegexs(): Array<String> = emptyArray
    }

    class TestFeatureFactory : FeatureFactoryImpl() {
        private val mockWifiFeatureProvider = Mockito.mock(WifiFeatureProvider::class.java)
        private val mockSavedNetworkRepository = Mockito.mock(SavedNetworkRepository::class.java)

        init {
            Mockito.`when`(mockWifiFeatureProvider.savedNetworkRepository)
                .thenReturn(mockSavedNetworkRepository)
            Mockito.`when`(mockSavedNetworkRepository.fetchSavedNetworksInfo())
                .thenReturn(emptyList())
        }

        override val wifiFeatureProvider: WifiFeatureProvider
            get() = mockWifiFeatureProvider
    }

    private val batteryIntent =
        Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_PLUGGED, 0)
            putExtra(BatteryManager.EXTRA_LEVEL, 50)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING)
        }
}
