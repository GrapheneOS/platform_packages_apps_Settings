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

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.app.admin.flags.Flags
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import androidx.annotation.RequiresPermission
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin
import com.android.settingslib.RestrictedLockUtilsInternal

/** The result of evaluating a restriction policy. */
data class PolicyResult(
    val enforcedAdmin: EnforcedAdmin? = null,
    val hasBaseRestriction: Boolean = false,
    val isAdvancedProtection: Boolean = false,
    val ecmIntent: Intent? = null,
)

/** Responsibility: Pure logic for evaluating a specific admin policy. */
fun interface RestrictionPolicy {
    fun evaluate(context: Context): PolicyResult
}

/** Policy for checking user restrictions via [RestrictedLockUtilsInternal]. */
class UserManagerPolicy(private val key: String, private val userId: Int = UserHandle.myUserId()) :
    RestrictionPolicy {

    @RequiresPermission(Manifest.permission.QUERY_ADMIN_POLICY)
    @Suppress("DEPRECATION")
    override fun evaluate(context: Context): PolicyResult {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin: EnforcedAdmin?
        val hasBase: Boolean

        if (Flags.policyTransparencyRefactorEnabled() && dpm != null) {
            val info =
                dpm.getEnforcingAdminsForPolicy(
                    DevicePolicyIdentifiers.getIdentifierForUserRestriction(key),
                    userId,
                )
            admin =
                if (info.allAdmins.isEmpty() || info.isOnlyEnforcedBySystem) {
                    null
                } else {
                    info.mostImportantEnforcingAdmin?.let {
                        EnforcedAdmin(it.componentName, key, it.userHandle)
                    }
                }
            hasBase = info.isOnlyEnforcedBySystem
        } else {
            admin = RestrictedLockUtilsInternal.checkIfRestrictionEnforced(context, key, userId)
            hasBase = RestrictedLockUtilsInternal.hasBaseUserRestriction(context, key, userId)
        }

        val isAdvancedProtection =
            RestrictedLockUtilsInternal.isPolicyEnforcedByAdvancedProtection(context, key, userId)
        return PolicyResult(admin, hasBase, isAdvancedProtection)
    }
}

/** Policy for checking if an accessibility service is disallowed. */
class AccessibilityServicePolicy(
    private val packageName: String,
    private val userId: Int = UserHandle.myUserId(),
) : RestrictionPolicy {

    override fun evaluate(context: Context): PolicyResult {
        val admin =
            RestrictedLockUtilsInternal.checkIfAccessibilityServiceDisallowed(
                context,
                packageName,
                userId,
            )
        val ecmIntent =
            RestrictedLockUtilsInternal.checkIfRequiresEnhancedConfirmation(
                context,
                AppOpsManager.OPSTR_BIND_ACCESSIBILITY_SERVICE,
                packageName,
            )
        return PolicyResult(enforcedAdmin = admin, ecmIntent = ecmIntent)
    }
}
