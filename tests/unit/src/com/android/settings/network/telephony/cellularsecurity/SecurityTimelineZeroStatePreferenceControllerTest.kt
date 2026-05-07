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
import android.telephony.SecurityAlgorithmUpdate
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.Spy

@RunWith(AndroidJUnit4::class)
class SecurityTimelineZeroStatePreferenceControllerTest {

    private companion object {
        private const val PREF_KEY = "security_timeline_zero_state_pref_key"
        private const val SUB_ID = 1
    }

    private val mContext: Context = ApplicationProvider.getApplicationContext()
    private val mCellularSecurityManager: CellularSecurityManager =
        CellularSecurityManager.getInstance(mContext)
    private var mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private lateinit var mController: SecurityTimelineZeroStatePreferenceController
    private val mSecurityUpdate: SecurityAlgorithmUpdate = getSecurityAlgorithm()

    @Spy private val mPreference: Preference = Preference(mContext)

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)

        mPreference.setKey(PREF_KEY)
        mPreferenceScreen.addPreference(mPreference)
        mController = SecurityTimelineZeroStatePreferenceController(mContext, PREF_KEY)
    }

    @After
    fun tearDown() {
        mCellularSecurityManager.clear()
    }

    @Test
    fun getAvailabilityStatus_noTimelineEvents_returnsAvailable() {
        val status = mController.availabilityStatus

        assertEquals(AVAILABLE, status)
    }

    @Test
    fun getAvailabilityStatus_hasTimelineEvents_returnsConditionallyUnavailable() {
        mCellularSecurityManager.setSecurityAlgorithmUpdates(
            INVALID_SUBSCRIPTION_ID,
            mSecurityUpdate,
        )

        val status = mController.availabilityStatus

        assertEquals(CONDITIONALLY_UNAVAILABLE, status)
    }

    @Test
    fun updateVisibility_noTimelineEvents_setsPreferenceVisible() {
        mController.displayPreference(mPreferenceScreen)

        mController.updateVisibility(SUB_ID)

        verify(mPreference).isVisible = true
    }

    @Test
    fun updateVisibility_hasTimelineEvents_setsPreferenceInvisible() {
        mController.displayPreference(mPreferenceScreen)
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID, mSecurityUpdate)

        mController.updateVisibility(SUB_ID)

        verify(mPreference).isVisible = false
    }

    private fun getSecurityAlgorithm(): SecurityAlgorithmUpdate {
        return SecurityAlgorithmUpdate(1, 1, 1, false, System.currentTimeMillis())
    }
}
