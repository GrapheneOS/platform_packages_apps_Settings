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
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import android.view.View
import android.widget.AdapterView
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import com.android.settingslib.widget.SettingsSpinnerAdapter
import com.android.settingslib.widget.SettingsSpinnerPreference
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SimSpinnerPreferenceControllerTest {

    private companion object {
        private const val PREF_KEY = "sim_spinner_pref_key"
        private const val SUB_ID_1 = 1
        private const val SUB_ID_2 = 2
        private const val SIM_NAME_1 = "SIM 1"
        private const val SIM_NAME_2 = "SIM 2"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private var mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private lateinit var mController: SimSpinnerPreferenceController

    @Spy
    private val mSpinnerPreference: SettingsSpinnerPreference = SettingsSpinnerPreference(mContext)

    @Mock private lateinit var mSubscriptionManager: SubscriptionManager

    @Mock private lateinit var mSubscriptionInfo1: SubscriptionInfo

    @Mock private lateinit var mSubscriptionInfo2: SubscriptionInfo

    @Mock private lateinit var mAdapterView: AdapterView<*>

    @Mock private lateinit var mView: View

    @Mock private lateinit var mListener: SimSpinnerPreferenceController.OnItemSelectedListener

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)

        whenever(mSubscriptionInfo1.subscriptionId).thenReturn(SUB_ID_1)
        whenever(mSubscriptionInfo1.displayName).thenReturn(SIM_NAME_1)
        whenever(mSubscriptionInfo2.subscriptionId).thenReturn(SUB_ID_2)
        whenever(mSubscriptionInfo2.displayName).thenReturn(SIM_NAME_2)
        mSpinnerPreference.setKey(PREF_KEY)
        mPreferenceScreen.addPreference(mSpinnerPreference)
        whenever(mContext.getSystemService(SubscriptionManager::class.java))
            .thenReturn(mSubscriptionManager)
    }

    @Test
    fun getAvailabilityStatus_noSubscriptions_returnsConditionallyUnavailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(emptyList())
        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)

        assertEquals(CONDITIONALLY_UNAVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun getAvailabilityStatus_oneSubscription_returnsConditionallyUnavailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo1))
        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)

        assertEquals(CONDITIONALLY_UNAVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun getAvailabilityStatus_moreThanOneSubscription_returnsAvailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo1, mSubscriptionInfo2))
        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)

        assertEquals(AVAILABLE, mController.availabilityStatus)
    }

    @Test
    fun displayPreference_configuresSpinnerAndSetsSelection() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo1, mSubscriptionInfo2))

        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)
        mController.displayPreference(mPreferenceScreen)

        // Verify spinner adapter setup, listener registration, and initial selection at position 0
        val adapterCaptor =
            ArgumentCaptor.forClass(SettingsSpinnerAdapter::class.java)
                as ArgumentCaptor<SettingsSpinnerAdapter<CharSequence>>
        verify(mSpinnerPreference).setAdapter(adapterCaptor.capture())
        val capturedAdapter = adapterCaptor.value
        assertEquals(3, capturedAdapter.count)
        assertEquals(SIM_NAME_1, capturedAdapter.getItem(1).toString())
        assertEquals(SIM_NAME_2, capturedAdapter.getItem(2).toString())
        verify(mSpinnerPreference).setOnItemSelectedListener(mController)
        verify(mSpinnerPreference).setSelection(0)
    }

    @Test
    fun onItemSelected_positionZero_notifiesListenerWithInvalidSubId() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo1, mSubscriptionInfo2))
        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)
        mController.displayPreference(mPreferenceScreen)
        mController.setOnItemSelectedListener(mListener)

        // Position 0 maps to INVALID_SUBSCRIPTION_ID ("All SIMs")
        mController.onItemSelected(mAdapterView, mView, 0, 0L)

        verify(mListener).onItemSelected(INVALID_SUBSCRIPTION_ID)
    }

    @Test
    fun onItemSelected_positionOne_notifiesListenerWithFirstSimSubId() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo1, mSubscriptionInfo2))
        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)
        mController.displayPreference(mPreferenceScreen)
        mController.setOnItemSelectedListener(mListener)

        // Position 1 maps to SUB_ID_1
        mController.onItemSelected(mAdapterView, mView, 1, 1L)

        verify(mListener).onItemSelected(SUB_ID_1)
    }

    @Test
    fun onItemSelected_positionTwo_notifiesListenerWithSecondSimSubId() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo1, mSubscriptionInfo2))
        mController = SimSpinnerPreferenceController(mContext, PREF_KEY)
        mController.displayPreference(mPreferenceScreen)
        mController.setOnItemSelectedListener(mListener)

        // Position 2 maps to SUB_ID_2
        mController.onItemSelected(mAdapterView, mView, 2, 2L)

        verify(mListener).onItemSelected(SUB_ID_2)
    }
}
