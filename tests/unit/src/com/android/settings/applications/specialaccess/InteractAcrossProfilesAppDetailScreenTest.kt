/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.applications.specialaccess

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.PackageManager
import android.content.pm.UserInfo
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.applications.specialaccess.InteractAcrossProfilesAppDetailScreen.Companion.KEY_APP_PACKAGE_NAME
import com.android.settingslib.metadata.CatalystFlagProviderFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub

@RunWith(AndroidJUnit4::class)
class InteractAcrossProfilesAppDetailScreenTest {
    private val packageManager: PackageManager = mock()
    private val userManager: UserManager = mock()
    private val crossProfileApps: CrossProfileApps = mock()

    private val context: Context = mock {
        on { packageManager } doReturn packageManager
        on { getSystemServiceName(UserManager::class.java) } doReturn Context.USER_SERVICE
        on { getSystemService(Context.USER_SERVICE) } doReturn userManager
        on { getSystemServiceName(CrossProfileApps::class.java) } doReturn Context.CROSS_PROFILE_APPS_SERVICE
        on { getSystemService(Context.CROSS_PROFILE_APPS_SERVICE) } doReturn crossProfileApps
    }

    private val workHandle = UserHandle.of(10)
    private val personalHandle = UserHandle.of(0)
    private val workUserInfo = UserInfo(10, "work", UserInfo.FLAG_MANAGED_PROFILE)

    @Before
    fun setUp() {
        userManager.stub {
            on { getProfiles(UserHandle.myUserId()) } doReturn listOf(workUserInfo)
            on { isManagedProfile(10) } doReturn true
            on { getProfileParent(workHandle) } doReturn personalHandle
        }
        crossProfileApps.stub {
            on { canUserAttemptToConfigureInteractAcrossProfiles("app.found") } doReturn true
        }
    }

    @Test
    fun isAvailable_whenNoWorkProfile_returnsFalse() {
        packageManager.stub { on { getApplicationInfo("app.found", 0) } doReturn ApplicationInfo() }
        userManager.stub { on { getProfiles(UserHandle.myUserId()) } doReturn emptyList() }

        val screen = createScreen()

        assertThat(screen.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenNoProfileParent_returnsFalse() {
        packageManager.stub { on { getApplicationInfo("app.found", 0) } doReturn ApplicationInfo() }
        userManager.stub { on { getProfileParent(workHandle) } doReturn null }

        val screen = createScreen()

        assertThat(screen.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenAppInfoIsNull_returnsFalse() {
        packageManager.stub {
            on { getApplicationInfo("app.not.found", 0) } doThrow
                PackageManager.NameNotFoundException()
        }
        val screen = createScreen(packageName = "app.not.found")

        assertThat(screen.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenCannotAttemptConfigure_returnsFalse() {
        val appInfo = ApplicationInfo().apply { packageName = "app.found" }
        packageManager.stub { on { getApplicationInfo("app.found", 0) } doReturn appInfo }
        crossProfileApps.stub {
            on { canUserAttemptToConfigureInteractAcrossProfiles("app.found") } doReturn false
        }

        val screen = createScreen()

        assertThat(screen.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenAllConditionsMet_returnsTrue() {
        val appInfo = ApplicationInfo().apply { packageName = "app.found" }
        packageManager.stub { on { getApplicationInfo("app.found", 0) } doReturn appInfo }

        val screen = createScreen()

        assertThat(screen.isAvailable(context)).isTrue()
    }

    @Test
    fun availabilityDescription_returnsExpectedString() {
        packageManager.stub { on { getApplicationInfo("app.found", 0) } doReturn ApplicationInfo() }

        val screen = createScreen()

        assertThat(screen.availabilityDescription).isEqualTo(
            "Work profile must be enabled and app needs to be installed and able to configure across profiles settings."
        )
    }

    private fun createScreen(packageName: String = "app.found"): InteractAcrossProfilesAppDetailScreen {
        return if (CatalystFlagProviderFactory.catalystUseKeyParameters()) {
            InteractAcrossProfilesAppDetailScreen(
                context,
                InteractAcrossProfilesAppDetailScreen.parametersSchema.prepare(
                    KEY_APP_PACKAGE_NAME to packageName
                ),
            )
        } else {
            InteractAcrossProfilesAppDetailScreen(
                context,
                Bundle().apply { putString("app", packageName) },
            )
        }
    }
}
