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

package com.android.settings.notification

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.notification.BubbleNotificationSettingsApiScreen.Companion.PREFERENCE_KEY
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.HardwareUnsupportedException
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.google.common.truth.Truth.assertThat
import kotlin.test.Test
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivityManager

@RunWith(AndroidJUnit4::class)
class BubbleNotificationSettingsApiScreenTest {

    private val tester = ApiTester(BubbleNotificationSettingsApiScreen())
    @get:Rule val setFlagsRule = SetFlagsRule()

    private var activityManager: ShadowActivityManager? = null
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        activityManager =
            Shadow.extract<ShadowActivityManager?>(
                context.getSystemService(ActivityManager::class.java)
            )
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionNotifications() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_NOTIFICATIONS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getBubblesGlobalSetting_noSystemFeature_throwsHardwareUnsupportedException() {
        activityManager!!.setIsLowRamDevice(true)

        assertFailsWith<HardwareUnsupportedException> { tester.get<Boolean>(PREFERENCE_KEY) }
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun getBubblesGlobalSetting_hasSystemFeature_returnsValueFromSettings() {
        activityManager!!.setIsLowRamDevice(false)

        BubbleHelper.setEnabledUserWide(context, true)
        assertThat(tester.get<Boolean>(PREFERENCE_KEY)).isTrue()

        BubbleHelper.setEnabledUserWide(context, false)
        assertThat(tester.get<Boolean>(PREFERENCE_KEY)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    fun setBubblesGlobalSetting_updatesSettings() {
        activityManager!!.setIsLowRamDevice(false)
        shadowOf(context.applicationContext as Application).grantPermissions(WRITE_SECURE_SETTINGS)

        tester.set(PREFERENCE_KEY, true)
        assertThat(BubbleHelper.isEnabledUserWide(context)).isTrue()

        tester.set(PREFERENCE_KEY, false)
        assertThat(BubbleHelper.isEnabledUserWide(context)).isFalse()
    }
}
