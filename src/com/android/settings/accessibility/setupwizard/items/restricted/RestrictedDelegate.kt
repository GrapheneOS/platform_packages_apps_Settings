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

import android.content.Context
import android.content.Intent
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin

/** Delegate implementation of [RestrictedComponent]. */
class RestrictedDelegate(override var restrictionPolicy: RestrictionPolicy? = null) :
    RestrictedComponent {

    private var state = RestrictionState()

    override var onRestrictionStateChanged: (() -> Unit)? = null

    override var useAdminDisabledSummary: Boolean = false

    override val enforcedAdmin: EnforcedAdmin?
        get() = state.enforcedAdmin

    override val ecmIntent: Intent?
        get() = state.ecmIntent

    override val hasBaseRestriction: Boolean
        get() = state.hasBaseRestriction

    override val isAdvancedProtection: Boolean
        get() = state.isAdvancedProtection

    override val isRestricted: Boolean
        get() = state.isRestricted

    override fun syncState(context: Context) {
        val result = restrictionPolicy?.evaluate(context) ?: PolicyResult()

        val newState =
            RestrictionState(
                enforcedAdmin = result.enforcedAdmin,
                ecmIntent = result.ecmIntent,
                hasBaseRestriction = result.hasBaseRestriction,
                isAdvancedProtection = result.isAdvancedProtection,
            )

        if (state != newState) {
            state = newState
            onRestrictionStateChanged?.invoke()
        }
    }
}

private data class RestrictionState(
    val enforcedAdmin: EnforcedAdmin? = null,
    val ecmIntent: Intent? = null,
    val hasBaseRestriction: Boolean = false,
    val isAdvancedProtection: Boolean = false,
) {
    val isRestricted: Boolean
        get() = enforcedAdmin != null || hasBaseRestriction || ecmIntent != null
}
