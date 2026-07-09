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

package com.android.settings.accounts

import android.content.Context
import android.content.pm.UserInfo
import android.os.UserHandle
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.Utils
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settings.testutils2.FailedPreconditionException
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowUtils::class])
class ManagedProfileApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var mockUserManager: UserManager
    private lateinit var tester: ApiTester
    private val workProfileUser = UserHandle.of(10)
    private val primaryUser = UserHandle.of(0)

    @Before
    fun setUp() {
        context = androidx.test.core.app.ApplicationProvider.getApplicationContext()
        mockUserManager = mock(UserManager::class.java)

        // Register the mock service
        val shadowApp = shadowOf(context as android.app.Application)
        shadowApp.setSystemService(Context.USER_SERVICE, mockUserManager)

        tester = ApiTester(ManagedProfileApiScreen())
    }

    private fun setupWorkProfile(present: Boolean) {
        val primaryUserInfo = UserInfo(0, "Primary", 0)
        primaryUserInfo.userType = UserManager.USER_TYPE_FULL_SYSTEM

        if (present) {
            val workProfileInfo = UserInfo(10, "Work", 0)
            workProfileInfo.userType = UserManager.USER_TYPE_PROFILE_MANAGED

            whenever(mockUserManager.userProfiles).thenReturn(listOf(primaryUser, workProfileUser))
            whenever(mockUserManager.isManagedProfile(10)).thenReturn(true)
            whenever(mockUserManager.getUserInfo(0)).thenReturn(primaryUserInfo)
            whenever(mockUserManager.getUserInfo(10)).thenReturn(workProfileInfo)
        } else {
            whenever(mockUserManager.userProfiles).thenReturn(listOf(primaryUser))
            whenever(mockUserManager.isManagedProfile(10)).thenReturn(false)
            whenever(mockUserManager.getUserInfo(0)).thenReturn(primaryUserInfo)
            whenever(mockUserManager.getUserInfo(10)).thenReturn(null)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagEnabled_isNotNull() {
        setupWorkProfile(true)
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        setupWorkProfile(true)
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getLaunchIntent_hasIntent() {
        setupWorkProfile(true)
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    // Tests for "prf_work_mode_enabled" preference

    @Test
    fun getWorkMode_quietModeEnabled_returnsFalse() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(true)
        assertThat(tester.get<Boolean>("prf_work_mode_enabled")).isFalse()
    }

    @Test
    fun getWorkMode_quietModeDisabled_returnsTrue() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(false)
        assertThat(tester.get<Boolean>("prf_work_mode_enabled")).isTrue()
    }

    @Test
    fun setWorkMode_enable_disablesQuietMode() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(true)
        tester.set("prf_work_mode_enabled", true)
        verify(mockUserManager).requestQuietModeEnabled(false, workProfileUser)
    }

    @Test
    fun setWorkMode_disable_enablesQuietMode() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(false)
        tester.set("prf_work_mode_enabled", false)
        verify(mockUserManager).requestQuietModeEnabled(true, workProfileUser)
    }

    // Tests for "prf_contacts_search_enabled" get

    @Test
    fun getContactsSearch_noWorkProfile_throwsEnterpriseRestriction() {
        setupWorkProfile(false)
        assertThrows(EnterpriseRestrictionException::class.java) {
            tester.get<Boolean>("prf_contacts_search_enabled")
        }
    }

    @Test
    fun getContactsSearch_quietModeEnabled_returnsFalse() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(true)
        assertThat(tester.get<Boolean>("prf_contacts_search_enabled")).isFalse()
    }

    @Test
    fun getContactsSearch_enabledInSettings_returnsTrue() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(false)

        Settings.Secure.putIntForUser(
            context.contentResolver,
            Settings.Secure.MANAGED_PROFILE_CONTACT_REMOTE_SEARCH,
            1,
            workProfileUser.identifier
        )

        assertThat(tester.get<Boolean>("prf_contacts_search_enabled")).isTrue()
    }

    @Test
    fun getContactsSearch_disabledInSettings_returnsFalse() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(false)

        Settings.Secure.putIntForUser(
            context.contentResolver,
            Settings.Secure.MANAGED_PROFILE_CONTACT_REMOTE_SEARCH,
            0,
            workProfileUser.identifier
        )

        assertThat(tester.get<Boolean>("prf_contacts_search_enabled")).isFalse()
    }

    // Tests for "prf_contacts_search_enabled" set

    @Test
    fun setContactsSearch_noWorkProfile_throwsEnterpriseRestriction() {
        setupWorkProfile(false)
        assertThrows(EnterpriseRestrictionException::class.java) {
            tester.set("prf_contacts_search_enabled", true)
        }
    }

    @Test
    fun setContactsSearch_quietModeEnabled_throwsFailedPrecondition() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(true)
        assertThrows(FailedPreconditionException::class.java) {
            tester.set("prf_contacts_search_enabled", true)
        }
    }

    @Test
    fun setContactsSearch_enable_updatesSettings() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(false)

        tester.set("prf_contacts_search_enabled", true)

        val value = Settings.Secure.getIntForUser(
            context.contentResolver,
            Settings.Secure.MANAGED_PROFILE_CONTACT_REMOTE_SEARCH,
            0,
            workProfileUser.identifier
        )
        assertThat(value).isEqualTo(1)
    }

    @Test
    fun setContactsSearch_disable_updatesSettings() {
        setupWorkProfile(true)
        whenever(mockUserManager.isQuietModeEnabled(workProfileUser)).thenReturn(false)

        tester.set("prf_contacts_search_enabled", false)

        val value = Settings.Secure.getIntForUser(
            context.contentResolver,
            Settings.Secure.MANAGED_PROFILE_CONTACT_REMOTE_SEARCH,
            1,
            workProfileUser.identifier
        )
        assertThat(value).isEqualTo(0)
    }
}

@Implements(Utils::class)
class ShadowUtils {
    companion object {
        @Implementation @JvmStatic fun isNewTabNeeded(context: Context): Boolean = true
    }
}
