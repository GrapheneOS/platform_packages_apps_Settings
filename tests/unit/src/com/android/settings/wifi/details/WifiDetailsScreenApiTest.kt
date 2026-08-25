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

package com.android.settings.wifi.details

import android.content.Context
import android.content.ContextWrapper
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.wifi.details.WifiNetworkDetailsFragment.KEY_CHOSEN_WIFIENTRY_KEY
import com.android.settings.wifi.factory.WifiFeatureProvider
import com.android.settings.wifi.repository.SavedNetworkInfo
import com.android.settings.wifi.repository.SavedNetworkRepository
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class WifiDetailsScreenApiTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockWifiManager = mock<WifiManager>()
    private val mockWifiInfo = mock<WifiInfo>()
    private val wifiConfiguration = WifiConfiguration()

    private val context: Context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun getApplicationContext() = this

            override fun getSystemService(name: String): Any? =
                if (name == getSystemServiceName(WifiManager::class.java)) mockWifiManager
                else super.getSystemService(name)
        }

    // TODO(b/494298373): Replace SavedNetworkRepository with SaveNetwork.
    private val settingsApiContext = SettingsApiContext(context)
    private val mockSavedNetworkRepository = mock<SavedNetworkRepository>()
    private lateinit var provider: WifiFeatureProvider
    private lateinit var screen: WifiDetailsScreenApi
    private lateinit var tester: ApiTester

    @Before
    fun setUp() = runTest {
        wifiConfiguration.networkId = TEST_NETWORK_ID
        wifiConfiguration.SSID = "\"$TEST_SSID\""
        wifiConfiguration.allowAutojoin = true
        provider = FakeFeatureFactory.setupForTest().wifiFeatureProvider
        provider.stub { on { savedNetworkRepository } doReturn mockSavedNetworkRepository }
        mockSavedNetworkRepository.stub {
            onBlocking { fetchSavedNetworksInfo() } doReturn fakeInfos
            onBlocking { findSavedNetworkInfo(TEST_LOOKUP_KEY) } doReturn fakeInfos.first()
            on { getWifiConfiguration(TEST_LOOKUP_KEY) } doReturn wifiConfiguration
        }

        screen = WifiDetailsScreenApi()
        tester = ApiTester(screen, context)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionMobileData() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_MOBILE_DATA)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun launchScreenExtra_parameterized_returnsCorrectExtras() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val extras = screen.getLaunchScreenExtra(context)

        assertThat(extras.getString(KEY_CHOSEN_WIFIENTRY_KEY)).isEqualTo(TEST_KEY)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getParameterOptions_returnsCorrectOptions() = runTest {
        val options = tester.getParameterOptions(WifiDetailsScreenApi.PARAMETER_KEY)

        assertThat(options).contains(TEST_LOOKUP_KEY)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getSsid_returnsCorrectSsid() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val ssid = tester.get<String>(WifiDetailsScreenApi.SSID_PREF_KEY)

        assertThat(ssid).isEqualTo(TEST_SSID)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getIsConnected_whenConnected_returnsTrue() = runTest {
        mockWifiInfo.stub {
            on { networkId } doReturn TEST_NETWORK_ID
            on { ssid } doReturn "\"$TEST_SSID\""
        }
        mockWifiManager.stub { on { connectionInfo } doReturn mockWifiInfo }
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val isConnected = tester.get<Boolean>(WifiDetailsScreenApi.IS_CONNECTED_PREF_KEY)

        assertThat(isConnected).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getIsConnected_whenNotConnected_returnsFalse() = runTest {
        mockWifiInfo.stub {
            on { networkId } doReturn OTHER_NETWORK_ID
            on { ssid } doReturn "\"OTHER_SSID\""
        }
        mockWifiManager.stub { on { connectionInfo } doReturn mockWifiInfo }
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val isConnected = tester.get<Boolean>(WifiDetailsScreenApi.IS_CONNECTED_PREF_KEY)

        assertThat(isConnected).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getAutoConnect_valueIsTrue_returnsTrue() = runTest {
        wifiConfiguration.allowAutojoin = true
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val autoConnect = tester.get<Boolean>(WifiDetailsScreenApi.AUTO_CONNECT_PREF_KEY)

        assertThat(autoConnect).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getAutoConnect_valueIsFalse_returnsFalse() = runTest {
        wifiConfiguration.allowAutojoin = false
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val autoConnect = tester.get<Boolean>(WifiDetailsScreenApi.AUTO_CONNECT_PREF_KEY)

        assertThat(autoConnect).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setAutoConnect_valueIsTrue_setWifiConfiguration() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        tester.set(WifiDetailsScreenApi.AUTO_CONNECT_PREF_KEY, true)

        verify(mockSavedNetworkRepository).setWifiConfiguration(eq(TEST_LOOKUP_KEY), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setAutoConnect_valueIsFalse_setWifiConfiguration() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        tester.set(WifiDetailsScreenApi.AUTO_CONNECT_PREF_KEY, false)

        verify(mockSavedNetworkRepository).setWifiConfiguration(eq(TEST_LOOKUP_KEY), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getSecurity_returnsCorrectSecurity() = runTest {
        wifiConfiguration.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val security = tester.get<String>(WifiDetailsScreenApi.SECURITY_PREF_KEY)

        assertThat(security).isNotEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getNetworkUsage_metered_returnsMetered() = runTest {
        wifiConfiguration.meteredOverride = WifiConfiguration.METERED_OVERRIDE_METERED
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val usage = tester.get<Int>(WifiDetailsScreenApi.NETWORK_USAGE_PREF_KEY)

        assertThat(usage).isEqualTo(NetworkUsage.METERED.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getNetworkUsage_unmetered_returnsUnmetered() = runTest {
        wifiConfiguration.meteredOverride = WifiConfiguration.METERED_OVERRIDE_NOT_METERED
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val usage = tester.get<Int>(WifiDetailsScreenApi.NETWORK_USAGE_PREF_KEY)

        assertThat(usage).isEqualTo(NetworkUsage.UNMETERED.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getNetworkUsage_auto_returnsAuto() = runTest {
        wifiConfiguration.meteredOverride = WifiConfiguration.METERED_OVERRIDE_NONE
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val usage = tester.get<Int>(WifiDetailsScreenApi.NETWORK_USAGE_PREF_KEY)

        assertThat(usage).isEqualTo(NetworkUsage.AUTO.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setNetworkUsage_setWifiConfiguration() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        tester.set(WifiDetailsScreenApi.NETWORK_USAGE_PREF_KEY, NetworkUsage.METERED.asApiValue)

        verify(mockSavedNetworkRepository).setWifiConfiguration(eq(TEST_LOOKUP_KEY), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getShareNetwork_valueIsTrue_returnsTrue() = runTest {
        wifiConfiguration.shared = true
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val shared = tester.get<Boolean>(WifiDetailsScreenApi.SHARE_NETWORK_PREF_KEY)

        assertThat(shared).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getShareNetwork_valueIsFalse_returnsFalse() = runTest {
        wifiConfiguration.shared = false
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val shared = tester.get<Boolean>(WifiDetailsScreenApi.SHARE_NETWORK_PREF_KEY)

        assertThat(shared).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setShareNetwork_setWifiConfiguration() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        tester.set(WifiDetailsScreenApi.SHARE_NETWORK_PREF_KEY, true)

        verify(mockSavedNetworkRepository).setWifiConfiguration(eq(TEST_LOOKUP_KEY), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getAllowEditNetwork_valueIsTrue_returnsTrue() = runTest {
        wifiConfiguration.shared = true
        wifiConfiguration.setAllowedToUpdateByOtherUsers(true)
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val allowEdit = tester.get<Boolean>(WifiDetailsScreenApi.ALLOW_EDIT_NETWORK_PREF_KEY)

        assertThat(allowEdit).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getAllowEditNetwork_valueIsFalse_returnsFalse() = runTest {
        wifiConfiguration.setAllowedToUpdateByOtherUsers(false)
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        val allowEdit = tester.get<Boolean>(WifiDetailsScreenApi.ALLOW_EDIT_NETWORK_PREF_KEY)

        assertThat(allowEdit).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun setAllowEditNetwork_setWifiConfiguration() = runTest {
        val allParameters = screen.getAllPossibleParameters(context, settingsApiContext).first()
        screen.initializeParameters(allParameters)

        tester.set(WifiDetailsScreenApi.ALLOW_EDIT_NETWORK_PREF_KEY, true)

        verify(mockSavedNetworkRepository).setWifiConfiguration(eq(TEST_LOOKUP_KEY), any())
    }

    private companion object {
        const val TEST_SSID = "SSID1"
        const val TEST_KEY = "key1"
        const val TEST_NETWORK_ID = 123
        const val OTHER_NETWORK_ID = 456
        val TEST_LOOKUP_KEY = "${TEST_KEY.hashCode()}_${TEST_SSID}"

        private val fakeInfo1 = SavedNetworkInfo(ssid = TEST_SSID, key = TEST_KEY)
        private val fakeInfo2 = SavedNetworkInfo(ssid = "SSID2", key = "key2")
        private val fakeInfos = listOf(fakeInfo1, fakeInfo2)
    }
}
