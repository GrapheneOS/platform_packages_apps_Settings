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
package com.android.settings.spa.app.appinfo

import android.app.AppInteractionManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.UserManager
import android.permission.flags.Flags
import android.platform.test.annotations.RequiresFlagsDisabled
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.dx.mockito.inline.extended.ExtendedMockito
import com.android.settings.R
import com.android.settingslib.spa.testutils.delay
import com.android.settingslib.utils.StringUtil
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.MockitoSession
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.mockito.quality.Strictness

@RunWith(AndroidJUnit4::class)
class ManageAgentAppInteractionAccessPreferenceTest {
    @get:Rule(order = 0) val checkFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule()
    @get:Rule(order = 1) val composeTestRule = createComposeRule()

    @Mock private lateinit var appInteractionManager: AppInteractionManager
    @Mock private lateinit var packageManager: PackageManager
    @Mock private lateinit var userManager: UserManager

    private val context: Context =
        spy(ApplicationProvider.getApplicationContext()) {
            doNothing().whenever(mock).startActivityAsUser(any(), any())
        }

    private lateinit var mockSession: MockitoSession

    @Before
    fun setUp() {
        mockSession =
            ExtendedMockito.mockitoSession()
                .initMocks(this)
                .strictness(Strictness.LENIENT)
                .startMocking()
        whenever(context.getSystemService(Context.APP_INTERACTION_SERVICE))
            .thenReturn(appInteractionManager)
        doReturn(emptyMap<String, Int>())
            .whenever(appInteractionManager)
            .getInteractorAccessFlags(any())
        whenever(context.packageManager).thenReturn(packageManager)
        doReturn(false).whenever(packageManager).hasSystemFeature(any())
        whenever(context.getSystemService(Context.USER_SERVICE)).thenReturn(userManager)
        doReturn(false).whenever(userManager).isProfile

        doReturn(context).whenever(context).createContextAsUser(any(), anyInt())
    }

    @After
    fun tearDown() {
        mockSession.finishMocking()
    }

    @Test
    @RequiresFlagsDisabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun content_display_flagDisabled() {
        setContent()

        composeTestRule
            .onNodeWithText(
                context.getString(R.string.manage_agent_app_interaction_access_settings_title)
            )
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(
                StringUtil.getIcuPluralsString(
                    context,
                    0,
                    R.string.manage_agent_app_interaction_access_settings_summary,
                )
            )
            .assertDoesNotExist()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun content_display_flagEnabled() {
        setContent()

        composeTestRule
            .onNodeWithText(
                context.getString(R.string.manage_agent_app_interaction_access_settings_title)
            )
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                StringUtil.getIcuPluralsString(
                    context,
                    0,
                    R.string.manage_agent_app_interaction_access_settings_summary,
                )
            )
            .assertIsDisplayed()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun content_display_invalidAgent_flagEnabled() {
        doReturn(null).whenever(appInteractionManager).getInteractorAccessFlags(any())

        setContent()

        composeTestRule
            .onNodeWithText(
                context.getString(R.string.manage_agent_app_interaction_access_settings_title)
            )
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(
                StringUtil.getIcuPluralsString(
                    context,
                    0,
                    R.string.manage_agent_app_interaction_access_settings_summary,
                )
            )
            .assertDoesNotExist()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun content_display_isProfile_flagEnabled() {
        doReturn(true).whenever(userManager).isProfile

        setContent()

        composeTestRule
            .onNodeWithText(
                context.getString(R.string.manage_agent_app_interaction_access_settings_title)
            )
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(
                StringUtil.getIcuPluralsString(
                    context,
                    0,
                    R.string.manage_agent_app_interaction_access_settings_summary,
                )
            )
            .assertDoesNotExist()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun content_display_invalidFormFactor_flagEnabled() {
        for (formFactor in unsupportedFormFactors) {
            doReturn(true)
                .whenever(packageManager)
                .hasSystemFeature(ArgumentMatchers.eq(formFactor))
        }

        setContent()

        composeTestRule
            .onNodeWithText(
                context.getString(R.string.manage_agent_app_interaction_access_settings_title)
            )
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithText(
                StringUtil.getIcuPluralsString(
                    context,
                    0,
                    R.string.manage_agent_app_interaction_access_settings_summary,
                )
            )
            .assertDoesNotExist()
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_APP_INTERACTION_ACCESS_CONTROL_ENABLED)
    fun whenClick_startActivity() {
        setContent()
        composeTestRule.onRoot().performClick()
        composeTestRule.delay()

        val intent =
            argumentCaptor { verify(context).startActivityAsUser(capture(), any()) }.firstValue
        assertThat(intent.action).isEqualTo(AppInteractionManager.ACTION_MANAGE_INTERACTOR_ACCESS)
        assertThat(intent.getStringExtra(AppInteractionManager.EXTRA_INTERACTOR_PACKAGE_NAME))
            .isEqualTo(PACKAGE_NAME)
    }

    private fun setContent() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                ManageAgentAppInteractionAccessPreference(APP)
            }
        }
        composeTestRule.delay()
    }

    private companion object {
        const val PACKAGE_NAME = "package.name"

        val APP = ApplicationInfo().apply { packageName = PACKAGE_NAME }

        val unsupportedFormFactors: List<String> =
            listOf(
                PackageManager.FEATURE_AUTOMOTIVE,
                PackageManager.FEATURE_LEANBACK,
                PackageManager.FEATURE_WATCH,
            )
    }
}
