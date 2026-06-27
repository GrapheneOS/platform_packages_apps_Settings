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

package com.android.settings.personalcontext

import android.content.Context
import android.content.res.Resources
import android.service.personalcontext.PersonalContextManager
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PersonalContextMainSwitchPreferenceControllerTest {

    private val context = mock<Context>()
    private val manager = mock<PersonalContextManager>()
    private val res = mock<Resources>()
    private lateinit var controller: PersonalContextMainSwitchPreferenceController

    @Before
    fun setUp() {
        context.stub {
            on { getSystemService(PersonalContextManager::class.java) } doReturn manager
            on { resources } doReturn res
        }
        res.stub {
            on {
                getBoolean(com.android.internal.R.bool.config_enablePersonalContextManagerService)
            } doReturn true
        }
        controller = PersonalContextMainSwitchPreferenceController(context, PREF_KEY)
    }

    @Test
    fun getAvailabilityStatus_available_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_managerNull_returnsUnsupported() {
        context.stub { on { getSystemService(PersonalContextManager::class.java) } doReturn null }
        val controller = PersonalContextMainSwitchPreferenceController(context, PREF_KEY)
        assertThat(controller.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_serviceDisabled_returnsUnsupported() {
        res.stub {
            on {
                getBoolean(com.android.internal.R.bool.config_enablePersonalContextManagerService)
            } doReturn false
        }
        assertThat(controller.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun isChecked_managerEnabled_returnsTrue() {
        manager.stub { on { isEnabled } doReturn true }
        assertThat(controller.isChecked).isTrue()
    }

    @Test
    fun isChecked_managerDisabled_returnsFalse() {
        manager.stub { on { isEnabled } doReturn false }
        assertThat(controller.isChecked).isFalse()
    }

    @Test
    fun setChecked_true_callsEnabledTrue() {
        controller.setChecked(true)
        verify(manager).isEnabled = true
    }

    @Test
    fun setChecked_false_callsEnabledFalse() {
        controller.setChecked(false)
        verify(manager).isEnabled = false
    }

    companion object {
        private const val PREF_KEY = "prf_personal_context_main_switch"
    }
}
