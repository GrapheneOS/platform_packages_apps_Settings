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
import android.telephony.SubscriptionManager
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController
import com.android.settings.network.SubscriptionUtil

/**
 * [BasePreferenceController] for visibility of no data avaaible preference for Security timeline
 * page.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class SimNamePreferenceController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey) {

    private val mSubInfos =
        SubscriptionUtil.getActiveSubscriptions(
            context.getSystemService(SubscriptionManager::class.java)
        )

    override fun getAvailabilityStatus(): Int {
        return if (mSubInfos.size == 1) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        val simNamePreference = screen.findPreference<Preference>(getPreferenceKey())
        simNamePreference?.title = mSubInfos.get(0).displayName?.toString().orEmpty()
    }
}
