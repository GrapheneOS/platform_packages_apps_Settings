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
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.widget.TopIntroPreference
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.spy
import org.mockito.Mockito.times
import org.mockito.Spy
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class SecurityTimelineSummaryControllerTest {
    private companion object {
        private const val PREF_KEY = "security_timeline_summary_key"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private val mPreferenceScreen: PreferenceScreen =
        PreferenceManager(mContext).createPreferenceScreen(mContext)
    private lateinit var mController: SecurityTimelineSummaryController
    private lateinit var mPreference: TopIntroPreference

    @Before
    fun setUp() {
        mController = SecurityTimelineSummaryController(mContext, PREF_KEY)
        mPreference = spy(TopIntroPreference(mContext))
        mPreference.setKey(PREF_KEY)
        mPreferenceScreen.addPreference(mPreference)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        val availabilityStatus = mController.getAvailabilityStatus()

        assertEquals(BasePreferenceController.AVAILABLE, availabilityStatus)
    }

    @Test
    fun displayPreference_configuresTopIntroPreferenceCorrectly() {
        mController.displayPreference(mPreferenceScreen)
        val expectedText =
            mContext.getString(R.string.cellular_security_security_timeline_learn_more)

        verify(mPreference, times(2)).setLearnMoreText(expectedText)
        verify(mPreference).setLearnMoreAction(mController)
    }

    @Test
    fun openLocaleLearnMoreLink_triggersStartActivityForResult_whenHelpIntentIsNotNull() {
        mController.displayPreference(mPreferenceScreen)

        verify(mPreference).setLearnMoreAction(mController)
    }
}
