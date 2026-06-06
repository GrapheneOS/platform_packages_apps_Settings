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
class LockSettingsOnboardingEventTest {

    @Test
    fun writeToParcel_shouldReadCorrectly() {
        val event =
            LockSettingsOnboardingEvent().apply {
                initialCredentialType = 1
                newCredentialType = 2
                fromSource = 3
                userId = 10
                duration = 12345L
                resultCode = 4
            }

        val actions = intArrayOf(1, 2, 3)
        val screenInfo = LockSettingsOnboardingScreenInfoEvent(5, 678L, actions)
        event.addScreenInfo(screenInfo)

        val parcel = Parcel.obtain()
        event.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)

        val result = LockSettingsOnboardingEvent.CREATOR.createFromParcel(parcel)

        assertThat(result.initialCredentialType).isEqualTo(1)
        assertThat(result.newCredentialType).isEqualTo(2)
        assertThat(result.fromSource).isEqualTo(3)
        assertThat(result.userId).isEqualTo(10)
        assertThat(result.duration).isEqualTo(12345L)
        assertThat(result.resultCode).isEqualTo(4)

        val screenInfos = result.screenInfos
        assertThat(screenInfos).hasSize(1)
        val resultScreenInfo = screenInfos[0]
        assertThat(resultScreenInfo.screen).isEqualTo(5)
        assertThat(resultScreenInfo.duration).isEqualTo(678L)
        assertThat(resultScreenInfo.actions).isEqualTo(actions)
    }

    @Test
    fun toString_shouldNotBeEmpty() {
        val event = LockSettingsOnboardingEvent()
        assertThat(event.toString()).isNotEmpty()
    }
}
