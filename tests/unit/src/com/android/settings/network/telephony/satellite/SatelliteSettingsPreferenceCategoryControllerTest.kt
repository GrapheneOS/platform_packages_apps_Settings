/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the \"License\");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an \"AS IS\" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.settings.network.telephony.satellite

import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settings.network.telephony.TelephonyFeatureProvider
import com.android.settings.overlay.FeatureFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SatelliteSettingsPreferenceCategoryControllerTest {
    private val mockFeatureFactory = mock<FeatureFactory>()
    private val mockTelephonyFeatureProvider = mock<TelephonyFeatureProvider>()
    private val mockSatelliteSettingsRepository = mock<SatelliteSettingsRepository>()
    private val mockPackageManager = mock<PackageManager>()

    private lateinit var mockContext: Context
    private val appProviderContext: Context = ApplicationProvider.getApplicationContext()
    private val preferenceScreen = PreferenceManager(appProviderContext).createPreferenceScreen(appProviderContext)
    private val category = PreferenceCategory(appProviderContext).apply { key = KEY }

    private lateinit var controller: SatelliteSettingsPreferenceCategoryController

    @Before
    fun setUp() {
        mockContext = spy(appProviderContext)
        doReturn(mockPackageManager).whenever(mockContext).packageManager
        whenever(mockSatelliteSettingsRepository.isSatelliteHardwareSupported()).thenReturn(true)

        FeatureFactory.setFactory(mockContext, mockFeatureFactory)
        whenever(mockFeatureFactory.telephonyFeatureProvider).thenReturn(mockTelephonyFeatureProvider)
        whenever(mockTelephonyFeatureProvider.satelliteSettingsRepository)
            .thenReturn(mockSatelliteSettingsRepository)

        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled()).thenReturn(true)
        controller = SatelliteSettingsPreferenceCategoryController(context = mockContext, key = KEY)
        preferenceScreen.addPreference(category)
    }

    @Test
    fun displayPreference_notSupported_hidesCategory() {
        controller.init(TEST_SUB_ID)
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(TEST_SUB_ID))
            .thenReturn(false)

        controller.displayPreference(preferenceScreen)

        assertThat(category.isVisible).isFalse()
    }

    @Test
    fun displayPreference_isSupported_showsCategory() {
        controller.init(TEST_SUB_ID)
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(TEST_SUB_ID))
            .thenReturn(true)

        controller.displayPreference(preferenceScreen)

        assertThat(category.isVisible).isTrue()
    }

    @Test
    fun displayPreference_withoutInit_usesInvalidSubId() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SubscriptionManager.INVALID_SUBSCRIPTION_ID))
            .thenReturn(true)

        controller.displayPreference(preferenceScreen)

        assertThat(category.isVisible).isTrue()
    }

    @Test
    fun getAvailabilityStatus_notSupported_returnsUnsupported() {
        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled()).thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(TEST_SUB_ID))
            .thenReturn(false)

        val status = controller.getAvailabilityStatus(TEST_SUB_ID)

        assertThat(status).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_supported_returnsAvailable() {
        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled()).thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(TEST_SUB_ID))
            .thenReturn(true)

        val status = controller.getAvailabilityStatus(TEST_SUB_ID)

        assertThat(status).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_uiDisabledButHardwareSupported_returnsAvailable() {
        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled()).thenReturn(false)
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(TEST_SUB_ID))
            .thenReturn(true)

        val status = controller.getAvailabilityStatus(TEST_SUB_ID)

        assertThat(status).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_hardwareFeatureMissing_returnsUnsupported() {
        whenever(mockSatelliteSettingsRepository.isSatelliteHardwareSupported()).thenReturn(false)

        val status = controller.getAvailabilityStatus(TEST_SUB_ID)

        assertThat(status).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    companion object {
        private const val KEY = "telephony_satellite_setting_key"
        private const val TEST_SUB_ID = 5
    }
}
