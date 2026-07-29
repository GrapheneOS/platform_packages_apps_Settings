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

package com.android.settings.bluetooth

import android.content.Context
import android.net.Uri
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.slice.Slice
import androidx.test.core.app.ApplicationProvider
import com.android.settings.slices.SlicePreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TopLevelBluetoothNearbyGroupControllerTest {

    private lateinit var context: Context
    private lateinit var controller: TopLevelBluetoothNearbyGroupController
    private val preferenceKey = "bluetooth_top_level_bt_nearby_slice"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        controller = TopLevelBluetoothNearbyGroupController(context, preferenceKey)
    }

    @Test
    fun displayPreference_initially_setsCategoryInvisible() {
        val screen = mock<PreferenceScreen>()
        val category = spy(PreferenceCategory(context))
        val slicePref = mock<SlicePreference>()
        screen.stub {
            on {
                findPreference<PreferenceCategory>(
                    TopLevelBluetoothNearbyGroupController.KEY_NEARBY_CATEGORY
                )
            } doReturn category
            on { findPreference<SlicePreference>(preferenceKey) } doReturn slicePref
        }

        controller.displayPreference(screen)

        assertThat(category.isVisible).isFalse()
    }

    @Test
    fun onChanged_nullSlice_setsCategoryInvisible() {
        val screen = mock<PreferenceScreen>()
        val category = spy(PreferenceCategory(context))
        category.isVisible = true
        val slicePref = mock<SlicePreference>()
        screen.stub {
            on {
                findPreference<PreferenceCategory>(
                    TopLevelBluetoothNearbyGroupController.KEY_NEARBY_CATEGORY
                )
            } doReturn category
            on { findPreference<SlicePreference>(preferenceKey) } doReturn slicePref
        }
        controller.displayPreference(screen)

        controller.onChanged(null)

        assertThat(category.isVisible).isFalse()
    }

    @Test
    fun onChanged_emptySlice_setsCategoryInvisible() {
        val screen = mock<PreferenceScreen>()
        val category = spy(PreferenceCategory(context))
        category.isVisible = true
        val slicePref = mock<SlicePreference>()
        screen.stub {
            on {
                findPreference<PreferenceCategory>(
                    TopLevelBluetoothNearbyGroupController.KEY_NEARBY_CATEGORY
                )
            } doReturn category
            on { findPreference<SlicePreference>(preferenceKey) } doReturn slicePref
        }
        controller.displayPreference(screen)

        val emptySlice = Slice.Builder(Uri.parse("content://test/uri")).build()
        controller.onChanged(emptySlice)

        assertThat(category.isVisible).isFalse()
    }

    @Test
    fun onChanged_validSliceWithItems_setsCategoryVisible() {
        val screen = mock<PreferenceScreen>()
        val category = spy(PreferenceCategory(context))
        category.isVisible = false
        val slicePref = mock<SlicePreference>()
        screen.stub {
            on {
                findPreference<PreferenceCategory>(
                    TopLevelBluetoothNearbyGroupController.KEY_NEARBY_CATEGORY
                )
            } doReturn category
            on { findPreference<SlicePreference>(preferenceKey) } doReturn slicePref
        }
        controller.displayPreference(screen)

        val sliceWithItem =
            Slice.Builder(Uri.parse("content://test/uri"))
                .addText("Device", null, listOf(android.app.slice.SliceItem.FORMAT_TEXT))
                .build()
        controller.onChanged(sliceWithItem)

        assertThat(category.isVisible).isTrue()
    }
}
