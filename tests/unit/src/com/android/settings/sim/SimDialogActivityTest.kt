/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.settings.sim

import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.test.annotation.UiThreadTest
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settingslib.spaprivileged.framework.common.userManager
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.`when` as whenever
import org.mockito.Spy
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule

@RunWith(AndroidJUnit4::class)
@UiThreadTest
class SimDialogActivityTest {
    @get:Rule val mockito: MockitoRule = MockitoJUnit.rule()

    @Spy private val context: Context = ApplicationProvider.getApplicationContext()

    @Mock private lateinit var userManager: UserManager
    @Mock private lateinit var subscriptionManager: SubscriptionManager

    private lateinit var activity: SimDialogActivity

    @Before
    fun setUp() {
        activity = MockSimDialogActivity()
        whenever(context.userManager).thenReturn(userManager)
        whenever(userManager.isGuestUser).thenReturn(false)
        whenever(userManager.isAdminUser).thenReturn(true)
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS))
            .thenReturn(false)
    }

    @Test
    fun isUiRestricted_normally_returnFalse() {
        assertThat(activity.isUiRestricted).isFalse()
    }

    @Test
    fun isUiRestricted_isNotAdminUser_returnTrue() {
        whenever(userManager.isAdminUser).thenReturn(false)

        assertThat(activity.isUiRestricted).isTrue()
    }

    @Test
    fun isUiRestricted_hasUserRestriction_returnTrue() {
        whenever(userManager.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS))
            .thenReturn(true)

        assertThat(activity.isUiRestricted).isTrue()
    }

    @Test
    fun isValidSubscriptionInfoForPreferredPick_nullInfo_returnsFalse() {
        assertThat(activity.isValidSubscriptionInfoForPreferredPick(null)).isFalse()
    }

    @Test
    fun isValidSubscriptionInfoForPreferredPick_embeddedProvisioningProfile_returnsFalse() {
        val info =
            SubscriptionInfo.Builder()
                .apply {
                    setEmbedded(true)
                    setProfileClass(SubscriptionManager.PROFILE_CLASS_PROVISIONING)
                    setOnlyNonTerrestrialNetwork(false)
                }
                .build()

        assertThat(activity.isValidSubscriptionInfoForPreferredPick(info)).isFalse()
    }

    @Test
    fun isValidSubscriptionInfoForPreferredPick_embeddedOnlyNtn_returnsFalse() {
        val info =
            SubscriptionInfo.Builder()
                .apply {
                    setEmbedded(true)
                    setProfileClass(SubscriptionManager.PROFILE_CLASS_OPERATIONAL)
                    setOnlyNonTerrestrialNetwork(true)
                }
                .build()

        assertThat(activity.isValidSubscriptionInfoForPreferredPick(info)).isFalse()
    }

    @Test
    fun isValidSubscriptionInfoForPreferredPick_validEmbeddedInfo_returnsTrue() {
        val info =
            SubscriptionInfo.Builder()
                .apply {
                    setEmbedded(true)
                    setProfileClass(SubscriptionManager.PROFILE_CLASS_OPERATIONAL)
                    setOnlyNonTerrestrialNetwork(false)
                }
                .build()

        assertThat(activity.isValidSubscriptionInfoForPreferredPick(info)).isTrue()
    }

    @Test
    fun isValidSubscriptionInfoForPreferredPick_normalSimInfo_returnsTrue() {
        val info = SubscriptionInfo.Builder().apply { setEmbedded(false) }.build()

        assertThat(activity.isValidSubscriptionInfoForPreferredPick(info)).isTrue()
    }

    @Test
    fun getPreferredSubscriptionWithExtraPreferredSim_missingExtra_returnsNull() {
        activity.intent = Intent()

        assertThat(activity.preferredSubscriptionWithExtraPreferredSim).isNull()
    }

    @Test
    fun getPreferredSubscriptionWithExtraPreferredSim_invalidSlotId_returnsNull() {
        activity.intent =
            Intent()
                .putExtra(
                    SimDialogActivity.PREFERRED_SIM,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                )

        assertThat(activity.preferredSubscriptionWithExtraPreferredSim).isNull()
    }

    @Test
    fun getPreferredSubscriptionWithExtraPreferredSim_hasExtra_returnsInfo() {
        val slotId = 0
        val info =
            SubscriptionInfo.Builder()
                .apply {
                    setId(1)
                    setSimSlotIndex(slotId)
                }
                .build()
        val intent = Intent().putExtra(SimDialogActivity.PREFERRED_SIM, slotId)
        activity.intent = intent
        whenever(context.getSystemService(SubscriptionManager::class.java))
            .thenReturn(subscriptionManager)
        whenever(subscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(slotId))
            .thenReturn(info)

        assertThat(activity.preferredSubscriptionWithExtraPreferredSim).isEqualTo(info)
    }

    @Test
    fun getPreferredSubscriptionWithExtraPreferredSim_noSubscriptionManager_returnsNull() {
        val slotId = 0
        val intent = Intent().putExtra(SimDialogActivity.PREFERRED_SIM, slotId)
        activity.intent = intent
        whenever(context.getSystemService(SubscriptionManager::class.java)).thenReturn(null)

        assertThat(activity.preferredSubscriptionWithExtraPreferredSim).isNull()
    }

    inner class MockSimDialogActivity : SimDialogActivity() {
        override fun getApplicationContext() = context
    }
}
