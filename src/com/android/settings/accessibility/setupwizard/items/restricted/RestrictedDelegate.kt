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

    override var onRestrictionStateChanged: (() -> Unit)? = null

    override var enforcedAdmin: EnforcedAdmin? = null
        private set(value) {
            if (field != value) {
                field = value
                onRestrictionStateChanged?.invoke()
            }
        }

    override var ecmIntent: Intent? = null
        private set(value) {
            if (field != value) {
                field = value
                onRestrictionStateChanged?.invoke()
            }
        }

    override var hasBaseRestriction: Boolean = false
        private set(value) {
            if (field != value) {
                field = value
                onRestrictionStateChanged?.invoke()
            }
        }

    override var isAdvancedProtection: Boolean = false
        private set(value) {
            if (field != value) {
                field = value
                onRestrictionStateChanged?.invoke()
            }
        }

    override val isRestricted: Boolean
        get() = enforcedAdmin != null || hasBaseRestriction || ecmIntent != null

    override var useAdminDisabledSummary: Boolean = false

    override fun syncState(context: Context) {
        val result = restrictionPolicy?.evaluate(context) ?: PolicyResult()

        // Update internal state which will trigger onRestrictionStateChanged if needed
        hasBaseRestriction = result.hasBaseRestriction
        enforcedAdmin = result.enforcedAdmin
        ecmIntent = result.ecmIntent
        isAdvancedProtection = result.isAdvancedProtection
    }
}
