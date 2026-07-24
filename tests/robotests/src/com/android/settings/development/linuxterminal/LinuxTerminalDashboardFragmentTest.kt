/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.development.linuxterminal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.development.linuxterminal.LinuxTerminalDashboardFragment.LinuxTerminalSearchIndexProvider
import com.android.settingslib.development.DevelopmentSettingsEnabler
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.spy
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner

/** Tests [LinuxTerminalDashboardFragment] */
@RunWith(RobolectricTestRunner::class)
class LinuxTerminalDashboardFragmentTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var preferenceUtils: LinuxTerminalPreferenceUtils

    private lateinit var context: Context
    private lateinit var searchIndexProvider: LinuxTerminalSearchIndexProvider

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        searchIndexProvider = spy(LinuxTerminalSearchIndexProvider(R.xml.linux_terminal_settings))
        doReturn(preferenceUtils).`when`(searchIndexProvider).preferenceUtils
    }

    @Test
    fun isPageSearchEnabled_devSettingsDisabled_returnsFalse() {
        DevelopmentSettingsEnabler.setDevelopmentSettingsEnabled(context, false)
        doReturn(true).`when`(preferenceUtils).isAvailable(context)

        assertThat(searchIndexProvider.isPageSearchEnabled(context)).isFalse()
    }

    @Test
    fun isPageSearchEnabled_devSettingsEnabled_terminalAvailable_returnsTrue() {
        DevelopmentSettingsEnabler.setDevelopmentSettingsEnabled(context, true)
        doReturn(true).`when`(preferenceUtils).isAvailable(context)

        assertThat(searchIndexProvider.isPageSearchEnabled(context)).isTrue()
    }

    @Test
    fun isPageSearchEnabled_devSettingsEnabled_terminalNotAvailable_returnsFalse() {
        DevelopmentSettingsEnabler.setDevelopmentSettingsEnabled(context, true)
        doReturn(false).`when`(preferenceUtils).isAvailable(context)

        assertThat(searchIndexProvider.isPageSearchEnabled(context)).isFalse()
    }

    @Test
    fun getNonIndexableKeys_pageDisabled_containsLinuxTerminalKey() {
        DevelopmentSettingsEnabler.setDevelopmentSettingsEnabled(context, false)
        doReturn(true).`when`(preferenceUtils).isAvailable(context)

        val nonIndexableKeys = searchIndexProvider.getNonIndexableKeys(context)

        assertThat(nonIndexableKeys).contains(PREF_KEY_ENABLE_LINUX_TERMINAL)
    }

    @Test
    fun getNonIndexableKeys_pageEnabled_doesNotContainLinuxTerminalKey() {
        DevelopmentSettingsEnabler.setDevelopmentSettingsEnabled(context, true)
        doReturn(true).`when`(preferenceUtils).isAvailable(context)

        val nonIndexableKeys = searchIndexProvider.getNonIndexableKeys(context)

        assertThat(nonIndexableKeys).doesNotContain(PREF_KEY_ENABLE_LINUX_TERMINAL)
    }

    private companion object {
        private const val PREF_KEY_ENABLE_LINUX_TERMINAL = "enable_linux_terminal"
    }
}
