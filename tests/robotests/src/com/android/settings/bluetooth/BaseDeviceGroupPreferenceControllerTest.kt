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
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BaseDeviceGroupPreferenceControllerTest {

    private class ConcreteDeviceGroupPreferenceController(context: Context, preferenceKey: String) :
        BaseDeviceGroupPreferenceController(context, preferenceKey) {
        var started = false
        var stopped = false

        override fun getAvailabilityStatus(): Int = AVAILABLE

        override fun onStart() {
            started = true
        }

        override fun onStop() {
            stopped = true
        }
    }

    private val preferenceKey = TEST_GROUP_KEY
    private lateinit var context: Context
    private lateinit var controller: ConcreteDeviceGroupPreferenceController
    private lateinit var preferenceGroup: PreferenceGroup
    private val preferenceScreen = mock<PreferenceScreen>()
    private val preferenceManager =
        mock<PreferenceManager>(defaultAnswer = Answers.RETURNS_DEEP_STUBS)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferenceGroup = spy(PreferenceScreen(context, null))
        preferenceGroup.stub { on { this.preferenceManager } doReturn preferenceManager }

        controller = ConcreteDeviceGroupPreferenceController(context, preferenceKey)
        controller.preferenceGroup = preferenceGroup
    }

    @Test
    fun onStart_lifecycleOwner_callsOnStart() {
        val owner = mock<LifecycleOwner>()
        controller.onStart(owner)
        assertThat(controller.started).isTrue()
    }

    @Test
    fun onStop_lifecycleOwner_callsOnStop() {
        val owner = mock<LifecycleOwner>()
        controller.onStop(owner)
        assertThat(controller.stopped).isTrue()
    }

    @Test
    fun displayPreference_becomeInvisible() {
        preferenceScreen.stub { on { findPreference<Preference>(any()) } doReturn preferenceGroup }

        controller.displayPreference(preferenceScreen)

        assertThat(preferenceGroup.isVisible).isFalse()
    }

    @Test
    fun onDeviceAdded_firstAdd_becomeVisibleAndPreferenceAdded() {
        val pref = Preference(context)
        pref.key = DEVICE_KEY_1

        controller.onDeviceAdded(pref)

        assertThat(preferenceGroup.isVisible).isTrue()
        assertThat(preferenceGroup.findPreference<Preference>(DEVICE_KEY_1)).isEqualTo(pref)
    }

    @Test
    fun onDeviceRemoved_lastRemove_becomeInvisibleAndPreferenceRemoved() {
        val pref = Preference(context)
        pref.key = DEVICE_KEY_1
        preferenceGroup.addPreference(pref)
        preferenceGroup.isVisible = true

        controller.onDeviceRemoved(pref)

        assertThat(preferenceGroup.isVisible).isFalse()
        assertThat(preferenceGroup.preferenceCount).isEqualTo(0)
    }

    companion object {
        private const val TEST_GROUP_KEY = "test_group_key"
        private const val DEVICE_KEY_1 = "device_key_1"
    }
}
