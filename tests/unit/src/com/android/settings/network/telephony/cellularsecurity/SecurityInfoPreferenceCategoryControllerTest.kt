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
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import com.android.settingslib.widget.SettingsSpinnerPreference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.Spy

@RunWith(AndroidJUnit4::class)
class SecurityInfoPreferenceCategoryControllerTest {
    private companion object {
        private const val PREF_KEY = "security_info_category_pref_key"
        private const val SUB_ID = 1
        private const val ENCRYPTION_2G = "2G encryption"

        private const val ENCRYPTION_3G = "3G encryption"

        private const val ENCRYPTION_4G = "4G encryption"

        private const val ENCRYPTION_5G = "5G encryption"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private var mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private val mCellularSecurityManager: CellularSecurityManager =
        CellularSecurityManager.getInstance(mContext)
    private lateinit var mController: SecurityInfoPreferenceCategoryController

    @Spy
    private val mSpinnerPreference: SettingsSpinnerPreference = SettingsSpinnerPreference(mContext)

    @Mock private lateinit var mSubscriptionManager: SubscriptionManager

    @Mock private lateinit var mSubscriptionInfo1: SubscriptionInfo

    @Mock private lateinit var mSubscriptionInfo2: SubscriptionInfo

    private lateinit var mPreferenceCategory: PreferenceCategory

    private var mSecurityUpdate2G =
        getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_GSM)

    private var mSecurityUpdate3G =
        getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_CS_SIGNALLING_3G)

    private var mSecurityUpdate4G =
        getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_LTE)

    private var mSecurityUpdate5G =
        getSecurityAlgorithm(SecurityAlgorithmUpdate.CONNECTION_EVENT_NAS_SIGNALLING_5G)

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        mPreferenceCategory = spy(PreferenceCategory(mContext))
        mPreferenceCategory.setKey(PREF_KEY)
        mPreferenceScreen.addPreference(mPreferenceCategory)
        mController = SecurityInfoPreferenceCategoryController(mContext, PREF_KEY)
    }

    @After
    fun tearDown() {
        mCellularSecurityManager.clear()
    }

    @Test
    fun getAvailabilityStatus_emptyAlgorithmUpdates_returnsAvailable() {
        val status = mController.availabilityStatus

        assertEquals(AVAILABLE, status)
    }

    @Test
    fun getAvailabilityStatus_hasSecurityUpdates_returnsConditionallyUnavailable() {
        mCellularSecurityManager.setSecurityAlgorithmUpdates(
            INVALID_SUBSCRIPTION_ID,
            mSecurityUpdate2G,
        )

        val status = mController.availabilityStatus

        assertEquals(CONDITIONALLY_UNAVAILABLE, status)
    }

    @Test
    fun updateSecurityInfo_creates2GCategoryFor2GEvent() {
        mController.displayPreference(mPreferenceScreen)
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID, mSecurityUpdate2G)

        mController.updateSecurityInfo(SUB_ID)

        verify(mPreferenceCategory).removeAll()

        val categoryCaptor = ArgumentCaptor.forClass(PreferenceCategory::class.java)
        verify(mPreferenceCategory).addPreference(categoryCaptor.capture())
        val addedCategory = categoryCaptor.value
        assertEquals(ENCRYPTION_2G, addedCategory.title)
    }

    @Test
    fun updateSecurityInfo_creates3GCategoryFor3GEvent() {
        mController.displayPreference(mPreferenceScreen)
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID, mSecurityUpdate3G)

        mController.updateSecurityInfo(SUB_ID)

        val categoryCaptor = ArgumentCaptor.forClass(PreferenceCategory::class.java)
        verify(mPreferenceCategory).addPreference(categoryCaptor.capture())
        val addedCategory = categoryCaptor.value
        assertEquals(ENCRYPTION_3G, addedCategory.title)
    }

    @Test
    fun updateSecurityInfo_creates4GCategoryFor4GEvent() {
        mController.displayPreference(mPreferenceScreen)
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID, mSecurityUpdate4G)

        mController.updateSecurityInfo(SUB_ID)

        val categoryCaptor = ArgumentCaptor.forClass(PreferenceCategory::class.java)
        verify(mPreferenceCategory).addPreference(categoryCaptor.capture())
        val addedCategory = categoryCaptor.value
        assertEquals(ENCRYPTION_4G, addedCategory.title)
    }

    @Test
    fun updateSecurityInfo_creates5GCategoryFor5GEvent() {
        mController.displayPreference(mPreferenceScreen)
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID, mSecurityUpdate5G)

        mController.updateSecurityInfo(SUB_ID)

        val categoryCaptor = ArgumentCaptor.forClass(PreferenceCategory::class.java)
        verify(mPreferenceCategory).addPreference(categoryCaptor.capture())
        val addedCategory = categoryCaptor.value
        assertEquals(ENCRYPTION_5G, addedCategory.title)
    }

    @Test
    fun updateSecurityInfo_insecureLevel_setsWarningWidgetLayout() {
        mController.displayPreference(mPreferenceScreen)
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID, mSecurityUpdate2G)

        mController.updateSecurityInfo(SUB_ID)

        val categoryCaptor = ArgumentCaptor.forClass(PreferenceCategory::class.java)
        verify(mPreferenceCategory).addPreference(categoryCaptor.capture())

        val addedCategory = categoryCaptor.value
        assertEquals(1, addedCategory.preferenceCount)

        val childPreference = addedCategory.getPreference(0)
        assertNotNull(childPreference.widgetLayoutResource)
    }

    private fun getSecurityAlgorithm(connectionEvent: Int): SecurityAlgorithmUpdate {
        return SecurityAlgorithmUpdate(connectionEvent, 1, 1, false, System.currentTimeMillis())
    }
}
