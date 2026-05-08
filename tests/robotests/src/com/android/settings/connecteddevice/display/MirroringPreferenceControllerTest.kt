/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.connecteddevice.display

import android.platform.test.annotations.EnableFlags
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.android.server.display.feature.flags.Flags.FLAG_ENABLE_DISPLAY_CONTENT_MODE_MANAGEMENT
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MirroringPreferenceControllerTest : ExternalDisplayTestBase() {

    private lateinit var controller: MirroringPreferenceController
    private val key = "pref_key_builtin_display_mirroring"

    @Before
    override fun setUp() {
        super.setUp()
        controller = MirroringPreferenceController(mContext, key, mMockedInjector)
    }

    @Test
    fun getAvailabilityStatus_desktopModeUnsupported_returnsUnsupportedOnDevice() {
        mFakeDesktopState.canEnterDesktopMode = false

        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_noEnabledConnectedDisplay_returnsConditionallyUnavailable() {
        mFakeDesktopState.canEnterDesktopMode = true
        // No connected displays in this setup
        updateDisplaysAndTopology(listOf())

        assertThat(controller.availabilityStatus).isEqualTo(CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_hasEnabledConnectedDisplay_returnsAvailable() {
        mFakeDesktopState.canEnterDesktopMode = true
        val externalDisplay = createExternalDisplay(DisplayIsEnabled.YES)
        updateDisplaysAndTopology(listOf(externalDisplay))

        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_DISPLAY_CONTENT_MODE_MANAGEMENT)
    fun isChecked_settingIsOn_returnsTrue() {
        Settings.Secure.putInt(mContext.contentResolver, MIRROR_SETTING, 1)
        assertThat(controller.isChecked).isTrue()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_DISPLAY_CONTENT_MODE_MANAGEMENT)
    fun isChecked_settingIsOff_returnsFalse() {
        Settings.Secure.putInt(mContext.contentResolver, MIRROR_SETTING, 0)
        assertThat(controller.isChecked).isFalse()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_DISPLAY_CONTENT_MODE_MANAGEMENT)
    fun setChecked_setsValueToSettings() {
        controller.setChecked(true)
        assertThat(Settings.Secure.getInt(mContext.contentResolver, MIRROR_SETTING)).isEqualTo(1)

        controller.setChecked(false)
        assertThat(Settings.Secure.getInt(mContext.contentResolver, MIRROR_SETTING)).isEqualTo(0)
    }
}
