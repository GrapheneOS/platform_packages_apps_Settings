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

package com.android.settings.notification

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RemoteVolumeSliderPreferenceTest {

    private lateinit var context: Context
    private lateinit var preference: RemoteVolumeSliderPreference

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preference = RemoteVolumeSliderPreference(context)
    }

    @Test
    fun setStream_doesNothing() {
        // Since setStream is overridden to do nothing in RemoteVolumeSliderPreference,
        // we just ensure no exception occurs and it accepts the call.
        preference.setStream(AudioManager.STREAM_RING)

        // Not throwing is the success criteria for do-nothing overridden methods in this context.
        assertThat(preference).isNotNull()
    }
}
