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

package com.android.settings.accessibility.colorcorrection.ui

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.text.Html
import androidx.test.core.app.ApplicationProvider
import com.android.graphics.surfaceflinger.flags.Flags as SurfaceFlingerFlags
import com.android.settings.R
import com.android.settingslib.R as SettingsLibR
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FooterPreferenceTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preference: FooterPreference = FooterPreference()

    @Test
    @DisableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getTitle_flagOff_returnsLegacySubtitle() {
        val title = preference.getTitle(context)

        assertThat(title.toString())
            .isEqualTo(
                Html.fromHtml(
                        context.getString(
                            SettingsLibR.string.accessibility_display_daltonizer_preference_subtitle
                        ),
                        Html.FROM_HTML_MODE_COMPACT,
                        /* imageGetter= */ null,
                        /* tagHandler= */ null,
                    )
                    .toString()
            )
    }

    @Test
    @EnableFlags(SurfaceFlingerFlags.FLAG_IMPROVE_COLOR_CORRECTION_NON_DESKTOP)
    fun getTitle_flagOn_returnsNewDescription() {
        val title = preference.getTitle(context)

        assertThat(title.toString())
            .isEqualTo(
                Html.fromHtml(
                        context.getString(R.string.color_correction_footer_description),
                        Html.FROM_HTML_MODE_COMPACT,
                        /* imageGetter= */ null,
                        /* tagHandler= */ null,
                    )
                    .toString()
            )
    }

    @Test
    fun getIntroductionTitle_returnsCorrectTitleRes() {
        assertThat(preference.introductionTitle)
            .isEqualTo(R.string.accessibility_daltonizer_about_title)
    }

    @Test
    fun getHelpResource_returnsCorrectHelpResource() {
        assertThat(preference.helpResource).isEqualTo(R.string.help_url_color_correction)
    }

    @Test
    fun getLearnMoreText_returnsCorrectLearnMoreText() {
        assertThat(preference.learnMoreText)
            .isEqualTo(R.string.accessibility_daltonizer_footer_learn_more_content_description)
    }

    @Test
    fun getKey_returnsCorrectKey() {
        assertThat(preference.key).isEqualTo(FooterPreference.KEY)
    }

    @Test
    fun getTags_returnUiOnlyPreference() {
        assertThat(preference.tags(context)).isEqualTo(arrayOf(UI_ONLY_PREFERENCE))
    }
}
