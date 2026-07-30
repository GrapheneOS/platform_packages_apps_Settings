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
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SimNamePreferenceControllerTest {

    private companion object {
        private const val PREF_KEY = "sim_name_pref_key"
        private const val TEST_SIM_NAME = "Google Fi"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private var mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private lateinit var mController: SimNamePreferenceController

    @Spy private val mPreference: Preference = Preference(mContext)

    @Mock private lateinit var mSubscriptionManager: SubscriptionManager

    @Mock private lateinit var mSubscriptionInfo: SubscriptionInfo

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)

        mPreference.setKey(PREF_KEY)
        mPreferenceScreen.addPreference(mPreference)
        whenever(mContext.getSystemService(SubscriptionManager::class.java))
            .thenReturn(mSubscriptionManager)
    }

    @Test
    fun getAvailabilityStatus_singleSubscription_returnsAvailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo))
        mController = SimNamePreferenceController(mContext, PREF_KEY)

        assertEquals(AVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun getAvailabilityStatus_noSubscriptions_returnsConditionallyUnavailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(emptyList())
        mController = SimNamePreferenceController(mContext, PREF_KEY)

        assertEquals(CONDITIONALLY_UNAVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun getAvailabilityStatus_multipleSubscriptions_returnsConditionallyUnavailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo, mSubscriptionInfo))
        mController = SimNamePreferenceController(mContext, PREF_KEY)

        assertEquals(CONDITIONALLY_UNAVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun displayPreference_singleSubscription_setsPreferenceTitle() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo))
        whenever(mSubscriptionInfo.displayName).thenReturn(TEST_SIM_NAME)
        mController = SimNamePreferenceController(mContext, PREF_KEY)

        mController.displayPreference(mPreferenceScreen)

        verify(mPreference).title = TEST_SIM_NAME
    }

    @Test
    fun displayPreference_nullDisplayName_setsEmptyStringTitle() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo))
        whenever(mSubscriptionInfo.displayName).thenReturn(null)
        mController = SimNamePreferenceController(mContext, PREF_KEY)

        mController.displayPreference(mPreferenceScreen)

        verify(mPreference).title = ""
    }
}
