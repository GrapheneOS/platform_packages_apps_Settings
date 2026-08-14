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

package com.android.settings.appinteraction

import android.app.AppInteractionManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager
import android.permission.flags.Flags
import android.platform.test.annotations.RequiresFlagsDisabled
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.CheckFlagsRule
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppInteractionAccessUtilTest {
    @get:Rule val checkFlagsRule: CheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule()

    private val userManager = mock<UserManager> { on { isProfile } doReturn false }

    private val packageManager =
        mock<PackageManager> {
            on { hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) } doReturn false
            on { hasSystemFeature(PackageManager.FEATURE_LEANBACK) } doReturn false
            on { hasSystemFeature(PackageManager.FEATURE_WATCH) } doReturn false
        }

    private val context =
        mock<Context> {
            on { getSystemService(Context.USER_SERVICE) } doReturn userManager
            on { getPackageManager() } doReturn packageManager
        }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun isAppInteractionAccessEnabled_validConfiguration_returnsTrue() {
        assertThat(AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)).isTrue()
    }

    @Test
    @RequiresFlagsDisabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun isAppInteractionAccessEnabled_flagDisabled_returnsFalse() {
        assertThat(AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)).isFalse()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun isAppInteractionAccessEnabled_isProfile_returnsFalse() {
        userManager.stub { on { isProfile } doReturn true }
        assertThat(AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)).isFalse()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun isAppInteractionAccessEnabled_automotive_returnsFalse() {
        packageManager.stub {
            on { hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) } doReturn true
        }
        assertThat(AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)).isFalse()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun isAppInteractionAccessEnabled_leanback_returnsFalse() {
        packageManager.stub {
            on { hasSystemFeature(PackageManager.FEATURE_LEANBACK) } doReturn true
        }
        assertThat(AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)).isFalse()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun isAppInteractionAccessEnabled_watch_returnsFalse() {
        packageManager.stub { on { hasSystemFeature(PackageManager.FEATURE_WATCH) } doReturn true }
        assertThat(AppInteractionAccessUtil.isAppInteractionAccessEnabled(context)).isFalse()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_otherGranted_returnsTrue() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_OTHER_GRANTED
                )
            )
            .isTrue()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_userGranted_returnsTrue() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_USER_GRANTED
                )
            )
            .isTrue()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_userRevoked_returnsFalse() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_USER_REVOKED
                )
            )
            .isFalse()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_otherRevoked_returnsFalse() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_OTHER_REVOKED
                )
            )
            .isFalse()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_pregranted_returnsTrue() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_PREGRANTED
                )
            )
            .isTrue()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_upgradeGranted_returnsTrue() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_UPGRADE_GRANTED
                )
            )
            .isTrue()
    }

    @Test
    fun isAppInteractionAccessStateAllowed_compatGranted_returnsTrue() {
        assertThat(
                AppInteractionAccessUtil.isAppInteractionAccessStateAllowed(
                    AppInteractionManager.ACCESS_FLAG_COMPAT_GRANTED
                )
            )
            .isTrue()
    }
}
