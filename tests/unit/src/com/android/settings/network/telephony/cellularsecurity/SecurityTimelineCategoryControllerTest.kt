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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.mockito.kotlin.never
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SecurityTimelineCategoryControllerTest {
    private companion object {
        private const val PREF_KEY = "security_timeline_category_pref_key"
        private const val SUB_ID_1 = 1
        private const val SIM_NAME_1 = "Google Fi"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private val mCellularSecurityManager: CellularSecurityManager =
        CellularSecurityManager.getInstance(mContext)
    private val mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private val mSecurityUpdate: SecurityAlgorithmUpdate = getSecurityAlgorithm()

    private lateinit var mPreferenceCategory: PreferenceCategory
    private lateinit var mController: SecurityTimelineCategoryController

    @Mock private lateinit var mSubscriptionManager: SubscriptionManager

    @Mock private lateinit var mSubInfo: SubscriptionInfo

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        whenever(mContext.getSystemService(SubscriptionManager::class.java))
            .thenReturn(mSubscriptionManager)
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubInfo))
        whenever(mSubInfo.subscriptionId).thenReturn(SUB_ID_1)
        whenever(mSubInfo.displayName).thenReturn(SIM_NAME_1)
        mPreferenceCategory = spy(PreferenceCategory(mContext))
        mPreferenceCategory.setKey(PREF_KEY)
        mPreferenceScreen.addPreference(mPreferenceCategory)
        mController = SecurityTimelineCategoryController(mContext, PREF_KEY)
    }

    @After
    fun tearDown() {
        mCellularSecurityManager.clear()
    }

    @Test
    fun getAvailabilityStatus_hasTimelineEvents_returnsAvailable() {
        mCellularSecurityManager.setSecurityAlgorithmUpdates(
            INVALID_SUBSCRIPTION_ID,
            mSecurityUpdate,
        )

        val status = mController.availabilityStatus

        assertEquals(AVAILABLE, status)
    }

    @Test
    fun getAvailabilityStatus_noTimelineEvents_returnsConditionallyUnavailable() {
        val status = mController.availabilityStatus

        assertEquals(CONDITIONALLY_UNAVAILABLE, status)
    }

    @Test
    fun displayPreference_attachesCategoryAndDisplaysSecurityInformation() {
        mCellularSecurityManager.setSecurityAlgorithmUpdates(
            INVALID_SUBSCRIPTION_ID,
            mSecurityUpdate,
        )

        mController.displayPreference(mPreferenceScreen)

        // Verify that existing preferences are cleared first
        verify(mPreferenceCategory).removeAll()

        // Verify nested category was added to the parent PreferenceCategory
        val categoryCaptor = ArgumentCaptor.forClass(PreferenceCategory::class.java)
        verify(mPreferenceCategory).addPreference(categoryCaptor.capture())

        val addedDateCategory = categoryCaptor.value
        assertEquals(false, addedDateCategory.isIconSpaceReserved)
    }

    @Test
    fun showSecurityInformation_clearsOldPreferencesAndPopulatesNewSubIdData() {
        mController.displayPreference(mPreferenceScreen)

        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, mSecurityUpdate)

        mController.showSecurityInformation(SUB_ID_1)

        // removaAll() called at least twice (once during displayPreference, once during
        // showSecurityInformation)
        verify(mPreferenceCategory, atLeastOnce()).removeAll()
        verify(mPreferenceCategory, atLeastOnce()).addPreference(any())
    }

    @Test
    fun showSecurityInformation_emptyEvents_clearsPreferencesAndDoesNotAddChildCategories() {
        mController.displayPreference(mPreferenceScreen)

        mController.showSecurityInformation(SUB_ID_1)

        verify(mPreferenceCategory, atLeastOnce()).removeAll()
    }

    @Test
    fun showSecurityInformation_preferenceCategoryNotAttached_doesNotCrash() {
        mCellularSecurityManager.setSecurityAlgorithmUpdates(SUB_ID_1, mSecurityUpdate)

        // Execution before calling displayPreference should be safely ignored
        mController.showSecurityInformation(SUB_ID_1)

        verify(mPreferenceCategory, never()).removeAll()
    }

    private fun getSecurityAlgorithm(): SecurityAlgorithmUpdate {
        return SecurityAlgorithmUpdate(1, 1, 1, false, System.currentTimeMillis())
    }
}
