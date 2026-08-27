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

package com.android.settings.restriction

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.app.admin.EnforcingAdmin
import android.app.admin.PolicyEnforcementInfo
import android.app.admin.PolicyIdentifier
import android.app.admin.flags.Flags
import android.content.Context
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowRestrictedLockUtilsInternal::class])
class PreferenceRestrictionMixinTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private val mockDevicePolicyManager = mock<DevicePolicyManager>()
    private val mockUserManager = mock<UserManager>()

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        context = app.baseContext
        Shadow.extract<ShadowContextImpl>(context).apply {
            setSystemService(Context.DEVICE_POLICY_SERVICE, mockDevicePolicyManager)
            setSystemService(Context.USER_SERVICE, mockUserManager)
        }
    }

    @After
    fun tearDown() {
        ShadowRestrictedLockUtilsInternal.reset()
    }

    // Dummy implementation of PreferenceRestrictionMixin for testing
    private class TestPreferenceRestrictionMixin(
        override val restrictionKeys: Array<String> = emptyArray(),
        override val restrictionPolicyIdentifiers: List<PolicyIdentifier<*>> = emptyList(),
    ) : PreferenceRestrictionMixin

    @Test
    fun isEnabled_noBaseRestriction_returnsTrue() {
        whenever(mockUserManager.hasBaseUserRestriction(eq("test_restriction"), any()))
            .thenReturn(false)
        val mixin = TestPreferenceRestrictionMixin(restrictionKeys = arrayOf("test_restriction"))

        assertThat(mixin.isEnabled(context)).isTrue()
    }

    @Test
    fun isEnabled_hasBaseRestriction_returnsFalse() {
        whenever(mockUserManager.hasBaseUserRestriction(eq("test_restriction"), any()))
            .thenReturn(true)
        val mixin = TestPreferenceRestrictionMixin(restrictionKeys = arrayOf("test_restriction"))

        assertThat(mixin.isEnabled(context)).isFalse()
    }

    @Test
    fun isRestricted_byUserRestriction_returnsTrue() {
        ShadowRestrictedLockUtilsInternal.setRestrictedByAdmin(true)
        val mixin = TestPreferenceRestrictionMixin(restrictionKeys = arrayOf("test_restriction"))

        assertThat(mixin.isRestricted(context)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING)
    fun isRestricted_byPolicy_flagEnabled_returnsTrue() {
        ShadowRestrictedLockUtilsInternal.setRestrictedByAdmin(false)

        val policyId = PolicyIdentifier<Int>("TEST_POLICY")
        val mixin = TestPreferenceRestrictionMixin(restrictionPolicyIdentifiers = listOf(policyId))

        val mockAdmin = mock<EnforcingAdmin>()
        val mockInfo =
            mock<PolicyEnforcementInfo> {
                on { allAdmins } doReturn listOf(mockAdmin)
                on { isOnlyEnforcedBySystem } doReturn false
                on { mostImportantEnforcingAdmin } doReturn mockAdmin
            }
        whenever(mockDevicePolicyManager.getEnforcingAdminsForPolicy(eq(policyId), any(), eq(true)))
            .thenReturn(mockInfo)

        assertThat(mixin.isRestricted(context)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING)
    fun isRestricted_byPolicy_flagDisabled_returnsFalse() {
        ShadowRestrictedLockUtilsInternal.setRestrictedByAdmin(false)

        val policyId = PolicyIdentifier<Int>("TEST_POLICY")
        val mixin = TestPreferenceRestrictionMixin(restrictionPolicyIdentifiers = listOf(policyId))

        val mockAdmin = mock<EnforcingAdmin>()
        val mockInfo =
            mock<PolicyEnforcementInfo> {
                on { allAdmins } doReturn listOf(mockAdmin)
                on { isOnlyEnforcedBySystem } doReturn false
                on { mostImportantEnforcingAdmin } doReturn mockAdmin
            }
        whenever(mockDevicePolicyManager.getEnforcingAdminsForPolicy(eq(policyId), any(), eq(true)))
            .thenReturn(mockInfo)

        assertThat(mixin.isRestricted(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING)
    fun isRestricted_noRestrictions_returnsFalse() {
        ShadowRestrictedLockUtilsInternal.setRestrictedByAdmin(false)

        val policyId = PolicyIdentifier<Int>("TEST_POLICY")
        val mixin = TestPreferenceRestrictionMixin(restrictionPolicyIdentifiers = listOf(policyId))

        val mockInfo =
            mock<PolicyEnforcementInfo> {
                on { allAdmins } doReturn emptyList()
                on { isOnlyEnforcedBySystem } doReturn false
            }
        whenever(mockDevicePolicyManager.getEnforcingAdminsForPolicy(eq(policyId), any(), eq(true)))
            .thenReturn(mockInfo)

        assertThat(mixin.isRestricted(context)).isFalse()
    }
}
