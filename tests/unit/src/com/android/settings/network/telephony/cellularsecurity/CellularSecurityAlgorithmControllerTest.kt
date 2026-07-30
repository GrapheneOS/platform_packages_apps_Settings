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
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.telephony.flags.Flags
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.Spy
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class CellularSecurityAlgorithmControllerTest {
    private companion object {
        private const val PREF_KEY = "cellular_security_algorithm_pref_key"
    }

    @Spy private val mContext: Context = ApplicationProvider.getApplicationContext()
    private lateinit var mController: CellularSecurityAlgorithmController

    @Mock private lateinit var mSubscriptionManager: SubscriptionManager

    @Mock private lateinit var mSubscriptionInfo: SubscriptionInfo

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        whenever(mContext.getSystemService(SubscriptionManager::class.java))
            .thenReturn(mSubscriptionManager)
        mController = CellularSecurityAlgorithmController(mContext, PREF_KEY)
    }

    @Test
    @EnableFlags(Flags.FLAG_KEY_ENABLE_CELLULAR_SECURITY_API)
    fun getAvailabilityStatus_supported_returnsAvailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList())
            .thenReturn(mutableListOf(mSubscriptionInfo))

        val status = mController.availabilityStatus

        assertEquals(AVAILABLE, status)
    }

    @Test
    @DisableFlags(Flags.FLAG_KEY_ENABLE_CELLULAR_SECURITY_API)
    fun getAvailabilityStatus_notSupported_flagNotSupported() {
        val status = mController.availabilityStatus

        assertEquals(CONDITIONALLY_UNAVAILABLE, status)
    }

    @Test
    @EnableFlags(Flags.FLAG_KEY_ENABLE_CELLULAR_SECURITY_API)
    fun getAvailabilityStatus_notSupported_returnsConditionallyUnavailable() {
        whenever(mSubscriptionManager.getActiveSubscriptionInfoList()).thenReturn(emptyList())

        val status = mController.availabilityStatus

        assertEquals(CONDITIONALLY_UNAVAILABLE, status)
    }
}
