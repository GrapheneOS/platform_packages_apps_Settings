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
import android.util.Log
import android.view.View
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.HelpUtils
import com.android.settingslib.widget.TopIntroPreference

/**
 * [BasePreferenceController] for visibility of security timeline page summary.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class SecurityTimelineSummaryController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey), View.OnClickListener {

    override fun getAvailabilityStatus(): Int {
        return AVAILABLE
    }

    public override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        val preference = screen.findPreference<TopIntroPreference>(getPreferenceKey())
        preference?.setLearnMoreText(
            mContext.getString(R.string.cellular_security_security_timeline_learn_more)
        )
        preference?.setLearnMoreAction(this)
    }

    fun openLocaleLearnMoreLink() {
        val helpUri = mContext.getString(R.string.security_timeline_learn_more_url)
        val helpIntent = HelpUtils.getHelpIntent(mContext, helpUri, javaClass.name)

        helpIntent?.let { intent -> mContext.startActivity(intent) }
            ?: Log.w(LOG_TAG, "HelpIntent is null")
    }

    override fun onClick(v: View) {
        openLocaleLearnMoreLink()
    }

    companion object {
        private const val LOG_TAG = "SecurityTimelineSummaryController"
    }
}
