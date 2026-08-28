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

package com.android.settings.input.gamecontroller

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/** Tests for [MappingPreferences] and [MappingPreference]. */
@RunWith(AndroidJUnit4::class)
class MappingPreferencesTest {

    @Test
    fun mappingPreferences_allKeysAreUnique() {
        val keys = MappingPreferences.ALL.map { it.key }
        assertThat(keys).containsNoDuplicates()
    }

    @Test
    fun mappingPreferences_allButtonsAreUnique() {
        val buttonKeyCodes = MappingPreferences.BUTTONS.map { it.button }
        assertThat(buttonKeyCodes).containsNoDuplicates()
    }

    @Test
    fun mappingPreferences_allByKey_matchesAllList() {
        assertThat(MappingPreferences.ALL_BY_KEY).hasSize(MappingPreferences.ALL.size)
        for (preference in MappingPreferences.ALL) {
            assertThat(MappingPreferences.ALL_BY_KEY[preference.key]).isEqualTo(preference)
        }
    }

    @Test
    fun mappingPreferences_itemsHaveValidFields() {
        for (preference in MappingPreferences.ALL) {
            assertThat(preference.key).isNotEmpty()
            assertThat(preference.nameResId).isNotEqualTo(0)
            assertThat(preference.iconResId).isNotEqualTo(0)
        }

        for (axisPref in MappingPreferences.AXES) {
            assertThat(axisPref.axes).isNotEmpty()
        }
    }
}
