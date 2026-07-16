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

package com.android.settings.safetycenter.ui.applock

import android.app.Activity
import android.app.ActivityManager
import com.android.settings.R
import com.android.settingslib.Utils.getColorAttrDefaultColor
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.spy
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLockActivityHelperTest {

    private lateinit var activity: Activity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setTheme(R.style.Theme_Settings)
    }

    @Test
    fun setupRecentsPrivacy_setsExpectedColorsAndDisablesScreenshot() {
        val spyActivity = spy(activity)
        AppLockActivityHelper.setupRecentsPrivacy(spyActivity)

        // Verify screenshot capability is disabled
        verify(spyActivity).setRecentsScreenshotEnabled(false)

        // Verify TaskDescription colors
        val captor = ArgumentCaptor.forClass(ActivityManager.TaskDescription::class.java)
        verify(spyActivity).setTaskDescription(captor.capture())
        val taskDescription = captor.value
        assertThat(taskDescription).isNotNull()
        assertThat(taskDescription.backgroundColor).isNotEqualTo(0)
        assertThat(taskDescription.statusBarColor).isNotEqualTo(0)
    }

    @Test
    fun restoreRecentsPrivacy_resetsColorsAndEnablesScreenshot() {
        val spyActivity = spy(activity)

        AppLockActivityHelper.restoreRecentsPrivacy(spyActivity)

        // Verify TaskDescription colors are restored to their expected values
        val captor = ArgumentCaptor.forClass(ActivityManager.TaskDescription::class.java)
        verify(spyActivity).setTaskDescription(captor.capture())
        val restoredTd = captor.value

        val expectedBgColor = getColorAttrDefaultColor(spyActivity, android.R.attr.colorBackground)
        assertThat(restoredTd.backgroundColor).isEqualTo(expectedBgColor)
        assertThat(restoredTd.statusBarColor)
            .isEqualTo(AppLockActivityHelper.NEAR_TRANSPARENT_STATUS_BAR_COLOR)

        // Verify screenshot capability is re-enabled
        verify(spyActivity).setRecentsScreenshotEnabled(true)
    }
}
