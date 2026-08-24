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

package com.android.settings.network.telephony

import android.content.Context
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
class SubscriptionSettingsRepositoryTest {

    private lateinit var context: Context
    private lateinit var repository: SubscriptionSettingsRepository
    private lateinit var subscriptionManager: SubscriptionManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        subscriptionManager = context.getSystemService(SubscriptionManager::class.java)

        repository = SubscriptionSettingsRepository(context)
    }

    @Test
    fun getVisibleActiveSubscriptionInfoList_queriesSubscriptionManager() {
        Shadows.shadowOf(subscriptionManager).setActiveSubscriptionInfos()

        val actualList: List<SubscriptionInfo> = repository.visibleActiveSubscriptionInfoList

        assertThat(actualList).isEmpty()
    }

    @Test
    fun getDefaultDataSubscriptionId_returnsDefaultDataSubId() {
        // Since getDefaultDataSubscriptionId is static, we can test it with the real Context that
        // utilizes the ShadowSubscriptionManager.
        val realContext: Context = ApplicationProvider.getApplicationContext()
        ShadowSubscriptionManager.setDefaultDataSubscriptionId(/* subId= */ 12345)

        val repository = SubscriptionSettingsRepository(realContext)

        assertThat(repository.defaultDataSubscriptionId).isEqualTo(/* expected= */ 12345)
    }
}
