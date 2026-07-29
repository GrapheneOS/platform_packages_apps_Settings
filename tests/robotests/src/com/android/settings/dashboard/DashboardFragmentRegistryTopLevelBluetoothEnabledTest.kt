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

package com.android.settings.dashboard

import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import com.android.settings.bluetooth.TopLevelBluetoothDashboardFragment
import com.android.settings.flags.Flags
import com.android.settingslib.drawer.CategoryKey
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSystemProperties::class])
class DashboardFragmentRegistryTopLevelBluetoothEnabledTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")
        DashboardFragmentRegistry.PARENT_TO_CATEGORY_KEY_MAP[
                TopLevelBluetoothDashboardFragment::class.java.name] =
            CategoryKey.CATEGORY_BLUETOOTH
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun parentToCategoryKeyMap_propEnabled_containsTopLevelBluetoothFragment() {
        val categoryKey =
            DashboardFragmentRegistry.PARENT_TO_CATEGORY_KEY_MAP[
                    TopLevelBluetoothDashboardFragment::class.java.name]
        assertThat(categoryKey).isEqualTo(CategoryKey.CATEGORY_BLUETOOTH)
    }
}
