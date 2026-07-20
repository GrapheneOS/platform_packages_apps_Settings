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
package com.android.settings.wifi.savedaccesspoints2

import android.content.Context
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.overlay.FeatureFactory
import com.android.settings.testutils.shadow.ShadowWifiManager
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowWifiManager::class])
class SavedAccessPointsWifiApiScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var shadowWifiManager: ShadowWifiManager
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        val wifiManager = context.getSystemService(WifiManager::class.java)
        shadowWifiManager = Shadow.extract(wifiManager)
        shadowWifiManager.setScanResults(emptyList())
        tester = ApiTester(SavedAccessPointsWifiApiScreen())
    }

    @Test
    fun getLaunchIntent_noSavedNetworks_throwsException() {
        assertThrows(FailedPreconditionException::class.java) {
            tester.getLaunchIntent()
        }
    }

    @Test
    fun getLaunchIntent_hasSavedNetworks_returnsIntent() {
        val config = WifiConfiguration().apply {
            SSID = "TestWifi"
            networkId = 1
        }
        shadowWifiManager.addNetwork(config)
        runBlocking {
            FeatureFactory.featureFactory.wifiFeatureProvider.savedNetworkRepository.refresh()
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val intent = tester.getLaunchIntent()
        assertThat(intent).isNotNull()
    }

    @Test
    fun getPreference_returnsSavedNetworksList() {
        val config = WifiConfiguration().apply {
            SSID = "TestWifi"
            networkId = 1
        }
        shadowWifiManager.addNetwork(config)
        runBlocking {
            FeatureFactory.featureFactory.wifiFeatureProvider.savedNetworkRepository.refresh()
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val result = tester.get<List<*>>(SavedAccessPointsWifiApiScreen.PREFERENCE_KEY_SAVED_NETWORKS_LIST)
        assertThat(result).isNotNull()
    }
}
