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

package com.android.settings.accessibility.setupwizard.items.restricted

import android.app.admin.DevicePolicyManager
import android.app.admin.DevicePolicyResources.Strings.Settings
import android.content.Context
import android.content.Intent
import android.view.View
import com.android.settings.R
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin
import com.google.android.setupdesign.items.Item
import com.google.android.setupdesign.view.RichTextView

/** Interface for components that can be restricted by admin policies. */
interface RestrictedComponent {
    /** The policy used to evaluate the restriction state. */
    var restrictionPolicy: RestrictionPolicy?

    /** Callback triggered when the restriction state changes. */
    var onRestrictionStateChanged: (() -> Unit)?

    /** The admin that enforced the restriction, if any. */
    val enforcedAdmin: EnforcedAdmin?

    /** The intent to show for Enhanced Confirmation Mode (ECM), if applicable. */
    val ecmIntent: Intent?

    /** Whether the component has a base user restriction (e.g. set via ADB). */
    val hasBaseRestriction: Boolean

    /** Whether the restriction is enforced by Advanced Protection. */
    val isAdvancedProtection: Boolean

    /** Whether the component is currently restricted. */
    val isRestricted: Boolean

    /** If true then we can use enabled/disabled by admin strings for summary. */
    var useAdminDisabledSummary: Boolean

    /** Synchronizes the restriction state by evaluating the policy. */
    fun syncState(context: Context)
}

/** Shared extension for consistent visual feedback for restricted components. */
fun RestrictedComponent.applyRestrictionVisuals(view: View) {
    val alpha = if (isRestricted) 0.5f else 1.0f

    view.findViewById<RichTextView>(R.id.sud_items_title)?.apply { this.alpha = alpha }

    view.findViewById<RichTextView>(R.id.sud_items_summary)?.apply {
        this.alpha = alpha
        if (isRestricted && useAdminDisabledSummary && !isAdvancedProtection) {
            text = getDisabledByAdminSummaryString(context)
            visibility = View.VISIBLE
        } else {
            val originalSummary = (this@applyRestrictionVisuals as? Item)?.summary
            text = originalSummary
            visibility = if (originalSummary.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
    }
}

private fun getDisabledByAdminSummaryString(context: Context): String {
    val dpm = context.getSystemService(DevicePolicyManager::class.java)
    return dpm?.resources?.getString(
        Settings.CONTROLLED_BY_ADMIN_SUMMARY,
        { context.getString(R.string.disabled_by_admin_summary_text) },
    ) ?: context.getString(R.string.disabled_by_admin_summary_text)
}
