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
package com.android.settings.network.telephony.cellularsecurity

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoAnnotations
import org.mockito.Spy

@RunWith(AndroidJUnit4::class)
class SecurityInfoScreenPreferenceControllerTest {
    private companion object {
        private const val PREF_KEY = "security_info_screen_pref_key"
        private const val TEST_SIM_NAME = "SimName"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private var mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private lateinit var mController: SecurityInfoScreenPreferenceController

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        mController = SecurityInfoScreenPreferenceController(mContext, PREF_KEY)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertEquals(AVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun setSimName_preferenceScreenAttached_updatesTitle() {
        // Attach preference screen via displayPreference
        mController.displayPreference(mPreferenceScreen)

        // Set SIM name
        mController.setSimName(TEST_SIM_NAME)

        // Verify title formatted string is passed to PreferenceScreen
        assertTrue(mPreferenceScreen.title.toString().contains(TEST_SIM_NAME))
    }
}
