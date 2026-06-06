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

import android.app.admin.DpcAuthority
import android.app.admin.EnforcingAdmin
import android.app.admin.PolicyEnforcementInfo
import android.content.ComponentName
import android.os.UserHandle
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/** Helper methods for testing [RestrictedComponent]s. */
object RestrictedItemTestHelper {

    fun setRestrictedByAdmin(key: String, restricted: Boolean) {
        ShadowRestrictedLockUtilsInternal.setRestrictedByAdmin(restricted)
        val dpmShadow = ShadowDevicePolicyManager.getShadow()
        if (restricted) {
            val admin =
                EnforcingAdmin(
                    "test.package",
                    DpcAuthority.DPC_AUTHORITY,
                    UserHandle.of(UserHandle.myUserId()),
                    ComponentName("test.package", "test.class"),
                )
            dpmShadow.setPolicyEnforcementInfoForUserRestriction(
                key,
                PolicyEnforcementInfo(listOf(admin)),
            )
        } else {
            dpmShadow.setPolicyEnforcementInfoForUserRestriction(
                key,
                PolicyEnforcementInfo(emptyList()),
            )
        }
    }

    fun setHasBaseRestriction(key: String, hasBase: Boolean) {
        ShadowRestrictedLockUtilsInternal.setHasBaseRestriction(hasBase)
        val dpmShadow = ShadowDevicePolicyManager.getShadow()
        if (hasBase) {
            val info =
                mock<PolicyEnforcementInfo> {
                    on { isOnlyEnforcedBySystem } doReturn true
                    on { allAdmins } doReturn emptyList()
                }
            dpmShadow.setPolicyEnforcementInfoForUserRestriction(key, info)
        } else {
            dpmShadow.setPolicyEnforcementInfoForUserRestriction(
                key,
                PolicyEnforcementInfo(emptyList()),
            )
        }
    }
}
