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

package com.android.settings.system

import android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import android.os.Process
import android.os.UserManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settingslib.RestrictedPreference
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

// LINT.IfChange
@RunWith(AndroidJUnit4::class)
class ResetDashboardScreenTest {
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val mockResources = mock<Resources>()
    private val context =
        object : ContextWrapper(appContext) {
            override fun getResources(): Resources = mockResources
        }

    private val preferenceScreenCreator = ResetDashboardScreen()

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Test
    fun isAvailable_configIsTrue_returnsTrue() {
        mockResources.stub { on { getBoolean(anyInt()) } doReturn true }

        assertThat(preferenceScreenCreator.isAvailable(context)).isTrue()
    }

    @Test
    fun isAvailable_configIsFalse_returnsFalse() {
        mockResources.stub { on { getBoolean(anyInt()) } doReturn false }

        assertThat(preferenceScreenCreator.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_flagEnabled_returnsEarly() {
        val lifecycleContext = mock<PreferenceLifecycleContext>()

        preferenceScreenCreator.onCreate(lifecycleContext)

        verify(lifecycleContext, never()).findPreference<RestrictedPreference>(anyString())
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onDestroy_flagEnabled_returnsEarly() {
        val lifecycleContext = mock<PreferenceLifecycleContext>()

        preferenceScreenCreator.onDestroy(lifecycleContext)

        verifyNoInteractions(lifecycleContext)
    }

    @Test
    @DisableFlags(FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onCreate_flagDisabled_registersObserverAndTriggersCallback() {
        val restrictedPreference = mock<RestrictedPreference>()
        val lifecycleContext = mock<PreferenceLifecycleContext> {
            on { applicationContext } doReturn appContext
            on {
                findPreference<RestrictedPreference>(ResetDashboardScreen.FACTORY_RESET_KEY)
            } doReturn restrictedPreference
        }

        preferenceScreenCreator.onCreate(lifecycleContext)

        val userManager = appContext.getSystemService(UserManager::class.java)
        shadowOf(userManager).setUserRestriction(
            Process.myUserHandle(),
            UserManager.DISALLOW_FACTORY_RESET,
            true,
        )

        appContext.sendBroadcast(Intent(UserManager.ACTION_USER_RESTRICTIONS_CHANGED))
        ShadowLooper.idleMainLooper()

        verify(restrictedPreference)
            .checkRestrictionAndSetDisabled(UserManager.DISALLOW_FACTORY_RESET)
        verify(lifecycleContext).notifyPreferenceChange(ResetDashboardScreen.FACTORY_RESET_KEY)
    }

    @Test
    @DisableFlags(FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onDestroy_flagDisabled_unregistersObserverAndNoCallbackTriggered() {
        val restrictedPreference = mock<RestrictedPreference>()
        val lifecycleContext = mock<PreferenceLifecycleContext> {
            on { applicationContext } doReturn appContext
            on {
                findPreference<RestrictedPreference>(ResetDashboardScreen.FACTORY_RESET_KEY)
            } doReturn restrictedPreference
        }

        preferenceScreenCreator.onCreate(lifecycleContext)
        preferenceScreenCreator.onDestroy(lifecycleContext)

        clearInvocations(restrictedPreference, lifecycleContext)

        val userManager = appContext.getSystemService(UserManager::class.java)
        shadowOf(userManager).setUserRestriction(
            Process.myUserHandle(),
            UserManager.DISALLOW_FACTORY_RESET,
            true,
        )
        appContext.sendBroadcast(Intent(UserManager.ACTION_USER_RESTRICTIONS_CHANGED))
        ShadowLooper.idleMainLooper()

        verifyNoInteractions(restrictedPreference)
        verify(lifecycleContext, never()).notifyPreferenceChange(anyString())
    }
}
// LINT.ThenChange(ResetPreferenceControllerTest.java)
