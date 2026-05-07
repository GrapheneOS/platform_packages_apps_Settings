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
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController

/**
 * [BasePreferenceController] for visibility of no data avaaible preference for Security timeline
 * page.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class SecurityInfoScreenPreferenceController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey) {

    private var mPreferenceScreen: PreferenceScreen? = null
    private var mSubId = INVALID_SUBSCRIPTION_ID

    override fun getAvailabilityStatus(): Int {
        return AVAILABLE
    }

    public override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        mPreferenceScreen = screen
    }

    fun setSimName(simName: String) {
        mPreferenceScreen?.title =
            mContext.resources.getString(R.string.cellular_security_information_title, simName)
    }
}
