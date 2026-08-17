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
import com.android.settings.R
import com.android.settingslib.drawer.CategoryKey
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PersonalContextSettingsTest {

    private val fragment = PersonalContextSettings()

    @Test
    fun getMetricsCategory_returnsPersonalContext() {
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.PERSONAL_CONTEXT)
    }

    @Test
    fun getPreferenceScreenResId_returnsPersonalContextSettingsXml() {
        val method =
            PersonalContextSettings::class.java.getDeclaredMethod("getPreferenceScreenResId")
        method.isAccessible = true
        val resId = method.invoke(fragment) as Int
        assertThat(resId).isEqualTo(R.xml.personal_context_settings)
    }

    @Test
    fun getLogTag_returnsPersonalContextSettings() {
        val method = PersonalContextSettings::class.java.getDeclaredMethod("getLogTag")
        method.isAccessible = true
        val tag = method.invoke(fragment) as String
        assertThat(tag).isEqualTo("PersonalContextSettings")
    }

    @Test
    fun getCategoryKey_returnsCategoryPersonalContext() {
        assertThat(fragment.categoryKey).isEqualTo(CategoryKey.CATEGORY_PERSONAL_CONTEXT)
    }
}
