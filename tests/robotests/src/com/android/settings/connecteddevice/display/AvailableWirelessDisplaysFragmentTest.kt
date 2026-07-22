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

package com.android.settings.connecteddevice.display

import android.app.Application
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.Settings
import com.android.settings.testutils.InstantTaskExecutorRule
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoAnnotations

@RunWith(AndroidJUnit4::class)
class AvailableWirelessDisplaysFragmentTest {

    @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()

    @get:Rule
    val activityScenarioRule = ActivityScenarioRule(Settings.TestingSettingsActivity::class.java)

    private lateinit var context: Application
    private lateinit var fragment: AvailableWirelessDisplaysFragment

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = ApplicationProvider.getApplicationContext()

        fragment = AvailableWirelessDisplaysFragment()
        activityScenarioRule.scenario.onActivity { activity ->
            activity.supportFragmentManager.beginTransaction().add(fragment, "testTag").commitNow()
        }
    }

    @Test
    fun showsPlaceholderPreference() {
        val placeholder =
            fragment.preferenceScreen.findPreference<Preference>(
                "no_available_displays_placeholder"
            )
        assertThat(placeholder).isNotNull()
        assertThat(placeholder!!.isVisible).isTrue()

        val category =
            fragment.preferenceScreen.findPreference<PreferenceCategory>(
                "available_wireless_displays_category"
            )
        assertThat(category).isNotNull()
        assertThat(category!!.isVisible).isFalse()
    }
}
