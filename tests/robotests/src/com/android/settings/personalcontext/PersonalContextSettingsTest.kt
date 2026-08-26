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
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.service.personalcontext.Flags
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settingslib.drawer.CategoryKey
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class])
class PersonalContextSettingsTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fragment = PersonalContextSettings()

    @Before
    fun setUp() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enablePersonalContextManagerService,
            true,
        )
        SettingsShadowResources.overrideResource(R.bool.config_personalContextSystemSettings, true)
    }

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

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun isPageSearchEnabled_allConditionsMet_returnsTrue() {
        assertThat(PersonalContextSettings.isPageSearchEnabled(context)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun isPageSearchEnabled_flagDisabled_returnsFalse() {
        assertThat(PersonalContextSettings.isPageSearchEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun isPageSearchEnabled_personalContextDisabled_returnsFalse() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.bool.config_enablePersonalContextManagerService,
            false,
        )
        assertThat(PersonalContextSettings.isPageSearchEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun isPageSearchEnabled_systemSettingsConfigDisabled_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_personalContextSystemSettings, false)
        assertThat(PersonalContextSettings.isPageSearchEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getNonIndexableKeys_systemSettingsConfigDisabled_containsXmlKeys() {
        SettingsShadowResources.overrideResource(R.bool.config_personalContextSystemSettings, false)
        val nonIndexableKeys =
            PersonalContextSettings.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(context)
        assertThat(nonIndexableKeys).contains("personal_context_settings")
    }
}
