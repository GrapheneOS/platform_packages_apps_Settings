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

package com.android.settings.network.telephony.satellite

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SatellitePreferenceTest {

    private lateinit var context: Context
    private lateinit var preference: SatellitePreference

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preference = SatellitePreference(context)
    }

    @Test
    fun shouldHideSecondTarget_default_returnsTrue() {
        assertThat(preference.isSecondTargetHidden()).isTrue()
    }

    @Test
    fun setSwitchVisibility_true_shouldHideSecondTargetReturnsFalse() {
        preference.setSwitchVisibility(true)
        assertThat(preference.isSecondTargetHidden()).isFalse()
    }

    @Test
    fun setSwitchVisibility_false_shouldHideSecondTargetReturnsTrue() {
        preference.setSwitchVisibility(true)
        preference.setSwitchVisibility(false)
        assertThat(preference.isSecondTargetHidden()).isTrue()
    }
}
