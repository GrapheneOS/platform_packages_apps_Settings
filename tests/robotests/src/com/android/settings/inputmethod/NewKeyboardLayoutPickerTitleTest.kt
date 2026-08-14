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

package com.android.settings.inputmethod

import android.app.settings.SettingsEnums
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NewKeyboardLayoutPickerTitleTest {

    private lateinit var context: Context
    private lateinit var fragment: NewKeyboardLayoutPickerTitle

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fragment = NewKeyboardLayoutPickerTitle()
    }

    @Test
    fun getMetricsCategory_returnsKeyboardsLayoutPickerTitle() {
        assertThat(fragment.metricsCategory)
            .isEqualTo(SettingsEnums.SETTINGS_KEYBOARDS_LAYOUT_PICKER_TITLE)
    }

    @Test
    fun searchIndexProvider_returnsEmptyDynamicRawDataToIndex() {
        val dynamicRawData =
            NewKeyboardLayoutPickerTitle.SEARCH_INDEX_DATA_PROVIDER.getDynamicRawDataToIndex(
                context,
                true, /* enabled */
            )

        // Because SEARCH_INDEX_DATA_PROVIDER's #isPageSearchEnabled returns false,
        // getDynamicRawDataToIndex should be an empty list.
        assertThat(dynamicRawData).isEmpty()
    }
}
