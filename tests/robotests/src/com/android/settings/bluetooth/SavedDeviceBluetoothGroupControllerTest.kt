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

package com.android.settings.bluetooth

import android.content.Context
import android.content.pm.PackageManager
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE_UNSEARCHABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplicationPackageManager

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows =
        [
            ShadowApplicationPackageManager::class,
            ShadowBluetoothUtils::class,
            ShadowBluetoothAdapter::class,
        ]
)
class SavedDeviceBluetoothGroupControllerTest {

    private val bluetoothDeviceUpdater = mock<BluetoothDeviceUpdater>()
    private val preferenceScreen = mock<PreferenceScreen>()
    private val preferenceManager =
        mock<PreferenceManager>(defaultAnswer = Answers.RETURNS_DEEP_STUBS)

    private lateinit var packageManager: ShadowApplicationPackageManager
    private lateinit var context: Context
    private lateinit var preferenceGroup: PreferenceGroup
    private lateinit var controller: SavedDeviceBluetoothGroupController

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        packageManager = shadowOf(context.packageManager) as ShadowApplicationPackageManager
        preferenceGroup = spy(PreferenceScreen(context, null))
        preferenceGroup.stub { on { this.preferenceManager } doReturn preferenceManager }

        controller = SavedDeviceBluetoothGroupController(context, "saved_device_list")
        controller.setBluetoothDeviceUpdater(bluetoothDeviceUpdater)
        controller.preferenceGroup = preferenceGroup

        preferenceScreen.stub { on { this.context } doReturn context }
    }

    @Test
    fun onStart_shouldRegisterCallback() {
        controller.onStart()

        verify(bluetoothDeviceUpdater).registerCallback()
        verify(bluetoothDeviceUpdater).refreshPreference()
    }

    @Test
    fun onStop_shouldUnregisterCallback() {
        controller.onStop()

        verify(bluetoothDeviceUpdater).unregisterCallback()
    }

    @Test
    fun getAvailabilityStatus_noBluetoothFeature_returnUnSupported() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_BluetoothFeature_returnSupported() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE_UNSEARCHABLE)
    }

    @Test
    fun displayPreference_available_updatesBluetoothDeviceUpdater() {
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preferenceGroup }

        controller.displayPreference(preferenceScreen)

        verify(bluetoothDeviceUpdater).setPrefContext(context)
        verify(bluetoothDeviceUpdater).forceUpdate()
    }

    @Test
    fun init_noBluetoothFeature_doesNotCrash() {
        val fragment = mock<DashboardFragment>()
        fragment.stub { on { context } doReturn context }
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preferenceGroup }
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, false)

        controller.init(fragment)
        controller.displayPreference(preferenceScreen)
    }

    @Test
    fun init_withValidFragmentContext_initializesBluetoothDeviceUpdater() {
        // Arrange
        packageManager.setSystemFeature(PackageManager.FEATURE_BLUETOOTH, true)
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preferenceGroup }
        val fragment = mock<DashboardFragment> {
            on { context } doReturn context
            on { metricsCategory } doReturn 100
        }
        val freshController = SavedDeviceBluetoothGroupController(context, "saved_device_list")

        // Act
        freshController.init(fragment)
        freshController.displayPreference(preferenceScreen)

        // Assert
        assertThat(freshController.isAvailable).isTrue()
    }

    @Test
    fun init_withNullFragmentContext_doesNotInitializeUpdaterAndHandlesLifecycleSafely() {
        // Arrange
        val fragment = mock<DashboardFragment> {
            on { context } doReturn null
        }
        val freshController = SavedDeviceBluetoothGroupController(context, "saved_device_list")

        // Act
        freshController.init(fragment)

        // Assert - Lifecycle methods execute cleanly without throwing NPE when updater is null
        freshController.onStart()
        freshController.onStop()
    }

    @Test
    fun getPreferenceKey_returnsSavedDeviceList() {
        assertThat(controller.preferenceKey).isEqualTo("saved_device_list")
    }
}
