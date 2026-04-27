/*
 * Copyright (C) 2025 The Android Open Source Project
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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.android.settings.EmptySetupWizardActivity
import com.android.settings.accessibility.setupwizard.items.RestrictedSwitchItem
import com.android.settings.accessibility.setupwizard.items.restricted.PolicyResult
import com.android.settings.accessibility.setupwizard.items.restricted.RestrictionPolicy
import com.android.settings.display.AutoBrightnessScreen
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner

/** Tests for [AutoBrightnessSwitchItemController]. */
@RunWith(RobolectricTestRunner::class)
class AutoBrightnessSwitchItemControllerTest {

    @get:Rule val activityScenarioRule = ActivityScenarioRule(EmptySetupWizardActivity::class.java)

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val item = RestrictedSwitchItem(context, null)
    private val mockDataStore = mock<KeyValueStore>()
    private lateinit var controller: AutoBrightnessSwitchItemController

    @Before
    fun setUp() {
        controller =
            AutoBrightnessSwitchItemController(
                context,
                item,
                autoBrightnessDataStore = mockDataStore,
            )
    }

    @Test
    fun onStart_registersObserverWithCorrectKey() {
        controller.onStart()

        val captor = argumentCaptor<KeyedObserver<String>>()
        verify(mockDataStore).addObserver(eq(AutoBrightnessScreen.KEY), captor.capture(), any())
    }

    @Test
    fun onStop_removesRegisteredObserver() {
        val captor = argumentCaptor<KeyedObserver<String>>()
        controller.onStart()
        verify(mockDataStore).addObserver(any(), captor.capture(), any())
        val capturedObserver = captor.firstValue

        controller.onStop()

        verify(mockDataStore).removeObserver(eq(AutoBrightnessScreen.KEY), eq(capturedObserver))
    }

    @Test
    fun onStop_withoutStart_doesNotAttemptRemoval() {
        controller.onStop()
        verify(mockDataStore, never()).removeObserver(any(), any())
    }

    @Test
    fun onStart_itemIsVisible() {
        controller.onStart()

        assertThat(item.isVisible()).isTrue()
    }

    @Test
    fun onStart_restricted_hidesItem() {
        item.restrictionPolicy = RestrictionPolicy { PolicyResult(enforcedAdmin = EnforcedAdmin()) }
        item.syncState(context)
        controller.onStart()

        assertThat(item.isVisible()).isFalse()
    }

    @Test
    fun dataStoreChange_updatesItemIsChecked() {
        val captor = argumentCaptor<KeyedObserver<String>>()
        controller.onStart()
        verify(mockDataStore).addObserver(eq(AutoBrightnessScreen.KEY), captor.capture(), any())

        mockDataStore.stub { on { getBoolean(AutoBrightnessScreen.KEY) } doReturn true }
        captor.firstValue.onKeyChanged(AutoBrightnessScreen.KEY, 1)

        assertThat(item.isChecked).isTrue()
    }

    @Test
    fun onItemSelected_togglesDataStore() {
        mockDataStore.stub { on { getBoolean(AutoBrightnessScreen.KEY) } doReturn false }
        item.isChecked = false

        activityScenarioRule.scenario.onActivity { activity ->
            controller.onItemSelected(activity)

            verify(mockDataStore).setBoolean(AutoBrightnessScreen.KEY, true)
        }
    }

    @Test
    fun onItemSelected_restricted_doesNotToggleDataStore() {
        // Mock a restriction
        item.restrictionPolicy = RestrictionPolicy { PolicyResult(enforcedAdmin = EnforcedAdmin()) }
        item.syncState(context)

        mockDataStore.stub { on { getBoolean(AutoBrightnessScreen.KEY) } doReturn false }
        item.isChecked = false

        activityScenarioRule.scenario.onActivity { activity ->
            controller.onItemSelected(activity)

            verify(mockDataStore, never()).setBoolean(any(), any())
        }
    }

    @Test
    fun onItemSelected_restrictedByEcm_doesNotToggleDataStore() {
        // Mock an ECM restriction
        item.restrictionPolicy = RestrictionPolicy {
            PolicyResult(ecmIntent = android.content.Intent())
        }
        item.syncState(context)

        mockDataStore.stub { on { getBoolean(AutoBrightnessScreen.KEY) } doReturn false }
        item.isChecked = false

        activityScenarioRule.scenario.onActivity { activity ->
            controller.onItemSelected(activity)

            verify(mockDataStore, never()).setBoolean(any(), any())
        }
    }
}
