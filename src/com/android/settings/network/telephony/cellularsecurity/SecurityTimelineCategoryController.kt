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
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.network.SubscriptionUtil
import java.time.format.DateTimeFormatter

/**
 * [BasePreferenceController] for visibility of no data avaaible preference for Security timeline
 * page.
 *
 * @param context context of settings
 * @param prefKey assigned within UI entry of XML file
 */
class SecurityTimelineCategoryController(context: Context, prefKey: String) :
    BasePreferenceController(context, prefKey) {

    private val mCellularSecurityManager = CellularSecurityManager.getInstance(context)
    private val simNameMap = HashMap<Int, CharSequence>()
    private var mSubId = INVALID_SUBSCRIPTION_ID
    private var mPreferenceCategory: PreferenceCategory? = null

    init {
        val mSubInfos: MutableList<SubscriptionInfo> =
            SubscriptionUtil.getActiveSubscriptions(
                mContext.getSystemService(SubscriptionManager::class.java)
            )
        for (subInfo in mSubInfos) {
            simNameMap[subInfo.subscriptionId] = subInfo.displayName
        }
    }

    override fun getAvailabilityStatus(): Int {
        return if (mCellularSecurityManager.getCellularSecurityTimelines(mSubId).size > 0) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        mPreferenceCategory =
            screen.findPreference<PreferenceCategory>(getPreferenceKey()) ?: return
        showSecurityInformation(mSubId)
    }

    public fun showSecurityInformation(subId: Int) {
        mPreferenceCategory?.removeAll() ?: return
        // If the subscription ID is invalid, the page will display all information pertaining to
        // the active SIM.
        val cellularSecurityTimelineList =
            mCellularSecurityManager.getCellularSecurityTimelines(subId)
        val groupedAndSortedEvents =
            cellularSecurityTimelineList.groupByDateDescending(DATE_FORMAT_GROUP)
        groupedAndSortedEvents.forEach { (_, eventList) ->
            if (eventList.isNotEmpty()) {
                val category =
                    PreferenceCategory(mContext).apply {
                        // Do not reserve icon space, so that the text moves all the way left.
                        isIconSpaceReserved = false
                    }
                mPreferenceCategory?.addPreference(category)
                category.title =
                    mContext.getRelativeDateTitle(eventList[0].timestampMillis, DATE_TIME_FORMAT)
                loadSecurityInfoByDate(eventList, category)
            }
        }
    }

    /** Render the provided cellularSecurityTimelineList into the preferenceScreen UI. */
    private fun loadSecurityInfoByDate(
        cellularSecurityTimelineList: List<CellularSecurityTimeline>,
        category: PreferenceCategory,
    ) {
        val formatter = DateTimeFormatter.ofPattern(TIME_FORMAT)
        for (securityTimeline in cellularSecurityTimelineList) {
            category.addPreference(createCellularSecurityTimeline(securityTimeline, formatter))
        }
    }

    private fun createCellularSecurityTimeline(
        cellularSecurityTimeline: CellularSecurityTimeline,
        formatter: DateTimeFormatter,
    ): Preference {
        return Preference(mContext).apply {
            title = cellularSecurityTimeline.getCellularInfo(mContext)
            summary =
                context.resources.getString(
                    R.string.security_timeline_event_time_sim_name,
                    cellularSecurityTimeline.timestampMillis.formatWith(formatter),
                    simNameMap[cellularSecurityTimeline.subscriptionId],
                )
            icon = mContext.getDrawable(cellularSecurityTimeline.icon)
        }
    }

    companion object {
        const val TIME_FORMAT = "hh:mm a"
        private const val DATE_TIME_FORMAT = "EEEE, MMMM d, yyyy"
        private const val DATE_FORMAT_GROUP = "yyyyMMdd"
    }
}
