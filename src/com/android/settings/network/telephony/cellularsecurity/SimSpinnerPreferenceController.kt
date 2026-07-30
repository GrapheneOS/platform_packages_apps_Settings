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
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.network.SubscriptionUtil
import com.android.settingslib.widget.SettingsSpinnerAdapter
import com.android.settingslib.widget.SettingsSpinnerPreference

/**
 * [BasePreferenceController] for visibility of sim spinner preference for Security timeline page.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class SimSpinnerPreferenceController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey), AdapterView.OnItemSelectedListener {

    private val simInfoMap = LinkedHashMap<Int, CharSequence>()
    private val subscriptionManager: SubscriptionManager =
        mContext.getSystemService(SubscriptionManager::class.java)
    private val mSubInfos: MutableList<SubscriptionInfo> =
        SubscriptionUtil.getActiveSubscriptions(subscriptionManager)
    private var mOnItemSelectedListener: OnItemSelectedListener? = null

    /** The interface for spinner selection callback. */
    fun interface OnItemSelectedListener {
        /** Callbacked when the spinner selection is changed. */
        fun onItemSelected(subId: Int)
    }

    override fun getAvailabilityStatus(): Int {
        return if (mSubInfos.size > 1) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        applySimSpinnerInfo(screen)
    }

    private fun applySimSpinnerInfo(screen: PreferenceScreen) {
        val spinner = screen.findPreference<SettingsSpinnerPreference>(getPreferenceKey()) ?: return
        simInfoMap[INVALID_SUBSCRIPTION_ID] =
            mContext.resources.getString(R.string.cellular_security_timeline_all_sim)
        for (subInfo in mSubInfos) {
            simInfoMap[subInfo.subscriptionId] = subInfo.displayName
        }
        val adapter =
            SettingsSpinnerAdapter<CharSequence>(mContext).apply { addAll(simInfoMap.values) }
        spinner.setAdapter(adapter)
        spinner.setOnItemSelectedListener(this)
        spinner.setSelection(0)
    }

    fun setOnItemSelectedListener(listener: OnItemSelectedListener?) {
        mOnItemSelectedListener = listener
    }

    override fun onItemSelected(adapterView: AdapterView<*>?, view: View, pos: Int, id: Long) {
        mOnItemSelectedListener?.onItemSelected(ArrayList(simInfoMap.keys)[pos])
    }

    override fun onNothingSelected(parent: AdapterView<*>?) {}
}
