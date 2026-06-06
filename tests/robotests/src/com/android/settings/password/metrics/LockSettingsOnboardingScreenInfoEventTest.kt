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

package com.android.settings.password.metrics

import android.os.Parcel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LockSettingsOnboardingScreenInfoEventTest {

    @Test
    fun writeToParcel_shouldReadCorrectly() {
        val actions = intArrayOf(1, 2)
        val event = LockSettingsOnboardingScreenInfoEvent(1, 1000L, actions)

        val parcel = Parcel.obtain()
        event.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)

        val result = LockSettingsOnboardingScreenInfoEvent.CREATOR.createFromParcel(parcel)

        assertThat(result.screen).isEqualTo(1)
        assertThat(result.duration).isEqualTo(1000L)
        assertThat(result.actions).isEqualTo(actions)
    }

    @Test
    fun toString_shouldNotBeEmpty() {
        val actions = intArrayOf(1, 2)
        val event = LockSettingsOnboardingScreenInfoEvent(1, 1000L, actions)
        assertThat(event.toString()).isNotEmpty()
    }
}
