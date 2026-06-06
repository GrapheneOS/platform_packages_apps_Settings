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

package com.android.settings.accessibility.setupwizard.items

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.core.content.withStyledAttributes
import com.android.settings.R
import com.android.settings.accessibility.setupwizard.items.restricted.RestrictedComponent
import com.android.settings.accessibility.setupwizard.items.restricted.RestrictedDelegate
import com.android.settings.accessibility.setupwizard.items.restricted.UserManagerPolicy
import com.android.settings.accessibility.setupwizard.items.restricted.applyRestrictionVisuals
import com.google.android.setupdesign.items.SwitchItem

/** An [SwitchItem] that can be disabled by a user restriction set by a device admin. */
class RestrictedSwitchItem(context: Context, attrs: AttributeSet?) :
    SwitchItem(context, attrs), RestrictedComponent by RestrictedDelegate() {

    private var isEnabledByUser: Boolean = true

    init {
        var userRestriction: String? = null
        context.withStyledAttributes(attrs, R.styleable.RestrictedItem) {
            userRestriction = getString(R.styleable.RestrictedItem_userRestriction)
            useAdminDisabledSummary =
                getBoolean(R.styleable.RestrictedItem_useAdminDisabledSummary, false)
        }

        isEnabledByUser = super.isEnabled()

        userRestriction?.let {
            restrictionPolicy = UserManagerPolicy(it)
            syncState(context)
        }
        updateEnabledState()

        onRestrictionStateChanged = {
            updateEnabledState()
            notifyItemChanged()
        }
    }

    /**
     * Intercepts requests to change the enabled state to track the requested state. The actual
     * state applied to the view also depends on admin restrictions.
     */
    override fun setEnabled(enabled: Boolean) {
        isEnabledByUser = enabled
        updateEnabledState()
    }

    override fun onBindView(view: View) {
        super.onBindView(view)
        applyRestrictionVisuals(view)
    }

    private fun updateEnabledState() {
        val enabled = isEnabledByUser && !isRestricted
        super.setEnabled(enabled)
    }
}
