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

package com.android.settings.notification.app

import android.app.ActivityManager
import android.app.NotificationManager.BUBBLE_PREFERENCE_ALL
import android.app.NotificationManager.BUBBLE_PREFERENCE_NONE
import android.app.NotificationManager.BUBBLE_PREFERENCE_SELECTED
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.ApplicationInfo.FLAG_INSTALLED
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.applications.AppInfoBase.ARG_PACKAGE_NAME
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.notification.BubbleHelper
import com.android.settings.notification.NotificationBackend
import com.android.settings.notification.app.AppBubbleNotificationSettingsApiScreen.BubbleOption
import com.android.settings.notification.app.AppBubbleNotificationSettingsApiScreen.Companion.PREFERENCE_KEY
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.HardwareUnsupportedException
import com.android.settings.testutils2.InvalidPreferenceException
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivityManager

@RunWith(AndroidJUnit4::class)
class AppBubbleNotificationSettingsApiScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var screen: AppBubbleNotificationSettingsApiScreen
    private lateinit var backend: NotificationBackend

    private val mockPackageManager = mock<PackageManager>()
    private var activityManager: ShadowActivityManager? = null

    @Before
    fun setUp() {
        // Sadly we cannot simply do shadowOf(packageManager).installPackage(packageInfo) because
        // AppListRepository calls hidden APIs not supported by Robolectric. Mock stuff instead.
        context =
            spy(ApplicationProvider.getApplicationContext()) {
                on { packageManager } doReturn mockPackageManager
            }
        val appInfo =
            ApplicationInfo().apply {
                packageName = PACKAGE
                this.enabled = true
                this.flags = FLAG_INSTALLED
            }
        val pkgInfo =
            PackageInfo().apply {
                packageName = PACKAGE
                applicationInfo = appInfo
            }
        mockPackageManager.stub {
            on {
                getInstalledApplicationsAsUser(any<PackageManager.ApplicationInfoFlags>(), anyInt())
            } doReturn listOf(appInfo)
            on { getPackageInfo(anyString(), any<PackageManager.PackageInfoFlags>()) } doReturn
                pkgInfo
            on { getPackageInfo(anyString(), anyInt()) } doReturn pkgInfo
            on { getPackageUid(eq(PACKAGE), any<PackageManager.PackageInfoFlags>()) } doReturn
                INSTALLED_UID
            on { getPackageUid(eq(PACKAGE), anyInt()) } doReturn INSTALLED_UID
        }
        activityManager =
            Shadow.extract<ShadowActivityManager?>(
                context.getSystemService(ActivityManager::class.java)
            )

        backend = mock<NotificationBackend>()

        screen = AppBubbleNotificationSettingsApiScreen()
        screen.notificationBackend = backend
        tester = ApiTester(screen, context)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        activityManager!!.setIsLowRamDevice(false)

        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchScreenExtras_mapsExtras() {
        activityManager!!.setIsLowRamDevice(false)

        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))

        val extras = tester.getLaunchScreenExtras()

        assertThat(extras.keySet().size).isEqualTo(1)
        assertThat(extras.getString(ARG_PACKAGE_NAME)).isEqualTo(PACKAGE)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getBubblesAppSetting_noSystemFeature_throwsHardwareUnsupportedException() {
        activityManager!!.setIsLowRamDevice(true)

        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))
        assertFailsWith<HardwareUnsupportedException> { tester.get<Boolean>(PREFERENCE_KEY) }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getBubblesAppSetting_globabllyDisabled_throwsInvalidPreferenceException() {
        activityManager!!.setIsLowRamDevice(false)
        BubbleHelper.setEnabledUserWide(context, false)

        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))
        assertFailsWith<InvalidPreferenceException> { tester.get<Boolean>(PREFERENCE_KEY) }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getBubblesAppSetting_hasSystemFeature_returnsValueFromBackend() {
        activityManager!!.setIsLowRamDevice(false)
        BubbleHelper.setEnabledUserWide(context, true)

        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))

        // Disabled
        backend.stub {
            on { getBubblePreference(eq(PACKAGE), any()) } doReturn BUBBLE_PREFERENCE_NONE
        }
        assertThat(tester.get<BubbleOption>(PREFERENCE_KEY)).isEqualTo(BUBBLE_PREFERENCE_NONE)

        // Selected
        backend.stub {
            on { getBubblePreference(eq(PACKAGE), any()) } doReturn BUBBLE_PREFERENCE_SELECTED
        }
        assertThat(tester.get<BubbleOption>(PREFERENCE_KEY)).isEqualTo(BUBBLE_PREFERENCE_SELECTED)

        // All
        backend.stub {
            on { getBubblePreference(eq(PACKAGE), any()) } doReturn BUBBLE_PREFERENCE_ALL
        }
        assertThat(tester.get<BubbleOption>(PREFERENCE_KEY)).isEqualTo(BUBBLE_PREFERENCE_ALL)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setBubblesAppSetting_updatesBackend() {
        activityManager!!.setIsLowRamDevice(false)

        screen.initializeParameters(screen.parametersSchema!!.prepare(ARG_PACKAGE_NAME to PACKAGE))
        tester.set(PREFERENCE_KEY, BUBBLE_PREFERENCE_NONE)
        verify(backend).setAllowBubbles(eq(PACKAGE), eq(INSTALLED_UID), eq(BUBBLE_PREFERENCE_NONE))

        tester.set(PREFERENCE_KEY, BUBBLE_PREFERENCE_SELECTED)
        verify(backend)
            .setAllowBubbles(eq(PACKAGE), eq(INSTALLED_UID), eq(BUBBLE_PREFERENCE_SELECTED))

        tester.set(PREFERENCE_KEY, BUBBLE_PREFERENCE_ALL)
        verify(backend).setAllowBubbles(eq(PACKAGE), eq(INSTALLED_UID), eq(BUBBLE_PREFERENCE_ALL))
    }

    companion object {
        private const val PACKAGE = "com.example.app"
        private const val INSTALLED_UID = 12345
    }
}
