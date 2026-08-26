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

package com.android.settings.personalcontext

import android.app.settings.SettingsEnums
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class PersonalContextAppInclusionFragmentTest {

    private val fragment = PersonalContextAppInclusionFragment()

    @Test
    fun getMetricsCategory_returnsPersonalContextAppInclusion() {
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.PERSONAL_CONTEXT_APP_INCLUSION)
    }

    @Test
    fun getPreferenceScreenResId_returnsPersonalContextAppInclusionXml() {
        val method =
            PersonalContextAppInclusionFragment::class
                .java
                .getDeclaredMethod("getPreferenceScreenResId")
        method.isAccessible = true
        val resId = method.invoke(fragment) as Int
        assertThat(resId).isEqualTo(R.xml.personal_context_app_inclusion)
    }

    @Test
    fun getLogTag_returnsPersonalContextAppInclusion() {
        val method = PersonalContextAppInclusionFragment::class.java.getDeclaredMethod("getLogTag")
        method.isAccessible = true
        val tag = method.invoke(fragment) as String
        assertThat(tag).isEqualTo("PersonalContextAppInclusion")
    }

    @Test
    fun onCreateOptionsMenu_showSystemFalse_addsShowSystemMenu() {
        val menu = mock<Menu>()
        val menuItem = mock<MenuItem>()
        doReturn(menuItem).whenever(menu).add(any<Int>(), any<Int>(), any<Int>(), any<Int>())

        ReflectionHelpers.setField(fragment, "showSystem", false)
        fragment.onCreateOptionsMenu(menu, mock())

        verify(menu)
            .add(eq(Menu.NONE), eq(Menu.FIRST), eq(Menu.NONE), eq(R.string.menu_show_system))
    }

    @Test
    fun onCreateOptionsMenu_showSystemTrue_addsHideSystemMenu() {
        val menu = mock<Menu>()
        val menuItem = mock<MenuItem>()
        doReturn(menuItem).whenever(menu).add(any<Int>(), any<Int>(), any<Int>(), any<Int>())

        ReflectionHelpers.setField(fragment, "showSystem", true)
        fragment.onCreateOptionsMenu(menu, mock())

        verify(menu)
            .add(eq(Menu.NONE), eq(Menu.FIRST), eq(Menu.NONE), eq(R.string.menu_hide_system))
    }

    @Test
    fun onSaveInstanceState_savesShowSystem() {
        ReflectionHelpers.setField(fragment, "showSystem", true)
        val bundle = Bundle()
        fragment.onSaveInstanceState(bundle)

        assertThat(bundle.getBoolean("show_system")).isTrue()
    }
}
