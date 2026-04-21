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

package com.android.settings.accessibility.setupwizard

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_CONTROLLER_NAME
import com.android.settings.R
import com.android.settings.accessibility.setupwizard.items.IllustrationCheckBoxItem
import com.android.settings.testutils.AccessibilityTestUtils
import com.android.settings.testutils.shadow.ShadowInputDevice
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests for [EditVolumeKeysShortcutController]. */
@Config(shadows = [ShadowInputDevice::class])
@RunWith(RobolectricTestRunner::class)
class EditVolumeKeysShortcutControllerTest {

    private val appContext: Application = ApplicationProvider.getApplicationContext()
    private val item = IllustrationCheckBoxItem()

    @Test
    fun bindData_setsSummary() {
        val controller = createController(setOf(MAGNIFICATION_CONTROLLER_NAME))

        controller.bindData(item)

        assertThat(item.summary)
            .isEqualTo(
                appContext.getString(R.string.accessibility_shortcut_edit_dialog_summary_hardware)
            )
    }

    @Test
    fun bindData_desktopSupported_setsDesktopImage() {
        AccessibilityTestUtils.setDesktopSupported(appContext, true)
        val controller = createController(setOf(MAGNIFICATION_CONTROLLER_NAME))

        controller.bindData(item)

        assertThat(item.imageResId)
            .isEqualTo(R.drawable.accessibility_shortcut_type_keyboard_volume_keys)
    }

    @Test
    fun bindData_desktopNotSupported_setsMobileImage() {
        AccessibilityTestUtils.setDesktopSupported(appContext, false)
        val controller = createController(setOf(MAGNIFICATION_CONTROLLER_NAME))

        controller.bindData(item)

        assertThat(item.imageResId).isEqualTo(R.drawable.accessibility_shortcut_type_volume_keys)
    }

    /** Creates the controller and its associated store. */
    private fun createController(targets: Set<String>) =
        EditVolumeKeysShortcutController.create(appContext, item, targets)
}
