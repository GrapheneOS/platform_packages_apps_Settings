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

import android.app.settings.SettingsEnums
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.colorandmotion.ui.RemoveAnimationsPreference
import com.android.settings.testutils.MetricsRule
import com.android.settings.testutils.SettingsStoreRule
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsGlobalStore
import com.google.android.setupdesign.items.ItemInflater
import com.google.android.setupdesign.items.SwitchItem
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Tests for [RemoveAnimationsSwitchItemController]. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class])
class RemoveAnimationsSwitchItemControllerTest {

    @get:Rule val settingsStoreRule = SettingsStoreRule()
    @get:Rule val setFlagsRule = SetFlagsRule()
    @get:Rule val metricsRule = MetricsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val item = SwitchItem(context, null)
    private val animationKeys = RemoveAnimationsPreference.getAnimationKeys()
    private val mockSwitchItem = mock<SwitchItem>()
    private val mockDataStore = mock<KeyValueStore>()
    private val controllerWithMockStore by lazy {
        RemoveAnimationsSwitchItemController(
            context,
            mockSwitchItem,
            removeAnimationsDataStore = mockDataStore,
        )
    }

    private lateinit var controller: RemoveAnimationsSwitchItemController

    @Before
    fun setUp() {
        SettingsShadowResources.overrideResource(
            R.bool.config_allow_remove_animations_in_setup_wizard,
            true,
        )
        controller = RemoveAnimationsSwitchItemController(context, item)
    }

    @Test
    fun getMetricsCategory_returnsCorrectCategory() {
        val expectedCategory = SettingsEnums.SUW_ACCESSIBILITY_TOGGLE_SCREEN_REMOVE_ANIMATIONS

        val metricsCategory = controller.metricsCategory

        assertThat(metricsCategory).isEqualTo(expectedCategory)
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onStart_itemIsVisible() {
        controller.onStart()

        assertThat(item.isVisible()).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun bindData_animationsEnabled_itemIsNotChecked() {
        RemoveAnimationsPreference.setAnimationEnabled(context, true)

        controller.bindData(item)

        assertThat(item.isChecked).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun bindData_animationsDisabled_itemIsChecked() {
        RemoveAnimationsPreference.setAnimationEnabled(context, false)

        controller.bindData(item)

        assertThat(item.isChecked).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun dataStoreChange_updatesItemIsChecked() {
        RemoveAnimationsPreference.setAnimationEnabled(context, true)
        controller.onStart()
        ShadowLooper.idleMainLooper()

        RemoveAnimationsPreference.setAnimationEnabled(context, false)
        ShadowLooper.idleMainLooper()

        assertThat(item.isChecked).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onCheckedChange_checkedTrue_disablesAnimations() {
        RemoveAnimationsPreference.setAnimationEnabled(context, true)
        controller.bindData(item)

        item.isChecked = true

        assertThat(RemoveAnimationsPreference.isAnimationEnabled(context)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onCheckedChange_checkedFalse_enablesAnimations() {
        RemoveAnimationsPreference.setAnimationEnabled(context, false)
        controller.bindData(item)

        item.isChecked = false

        assertThat(RemoveAnimationsPreference.isAnimationEnabled(context)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun bindData_unavailable_itemIsNotVisible() {
        SettingsShadowResources.overrideResource(
            R.bool.config_allow_remove_animations_in_setup_wizard,
            false,
        )

        controller.bindData(item)

        assertThat(item.isVisible()).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun bindData_nullAnimationScales_itemIsNotChecked() {
        val store = SettingsGlobalStore.get(context)
        for (key in animationKeys) {
            store.setValue(key, Float::class.javaObjectType, null)
        }

        controller.bindData(item)

        assertThat(item.isChecked).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onStop_afterOnStart_removesObservers() {
        RemoveAnimationsPreference.setAnimationEnabled(context, true)
        controller.onStart()
        ShadowLooper.idleMainLooper()

        controller.onStop()
        RemoveAnimationsPreference.setAnimationEnabled(context, false)
        ShadowLooper.idleMainLooper()

        assertThat(item.isChecked).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onStop_whenObserverIsNull_doesNotCrash() {
        controllerWithMockStore.onStop()

        verify(mockDataStore, never()).removeObserver(any(), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onStart_unavailable_doesNotRegisterObserver() {
        SettingsShadowResources.overrideResource(
            R.bool.config_allow_remove_animations_in_setup_wizard,
            false,
        )

        controllerWithMockStore.onStart()

        verify(mockDataStore, never()).addObserver(any(), any(), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onStart_withMockStore_registersObserverWithCorrectKey() {
        controllerWithMockStore.onStart()

        verify(mockDataStore)
            .addObserver(eq(RemoveAnimationsPreference.KEY), any<KeyedObserver<String>>(), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onStop_withMockStore_removesRegisteredObserver() {
        val captor = argumentCaptor<KeyedObserver<String>>()
        controllerWithMockStore.onStart()
        verify(mockDataStore).addObserver(any(), captor.capture(), any())
        val capturedObserver = captor.firstValue

        controllerWithMockStore.onStop()

        verify(mockDataStore)
            .removeObserver(eq(RemoveAnimationsPreference.KEY), eq(capturedObserver))
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun bindData_withMockStore_setsInitialSwitchStateFromDataStore() {
        mockDataStore.stub { on { getBoolean(eq(RemoveAnimationsPreference.KEY)) } doReturn true }

        controllerWithMockStore.bindData(mockSwitchItem)

        verify(mockSwitchItem).isChecked = true
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun dataStoreChange_withMockStore_triggersRebind() {
        val captor = argumentCaptor<KeyedObserver<String>>()
        controllerWithMockStore.onStart()
        verify(mockDataStore).addObserver(any(), captor.capture(), any())

        captor.firstValue.onKeyChanged(RemoveAnimationsPreference.KEY, 0)

        verify(mockDataStore, atLeastOnce()).getBoolean(eq(RemoveAnimationsPreference.KEY))
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun switchToggle_withMockStore_updatesDataStore() {
        val listenerCaptor = argumentCaptor<SwitchItem.OnCheckedChangeListener>()
        controllerWithMockStore.bindData(mockSwitchItem)
        verify(mockSwitchItem).setOnCheckedChangeListener(listenerCaptor.capture())
        val capturedListener = listenerCaptor.firstValue

        capturedListener.onCheckedChange(mockSwitchItem, true)

        verify(mockDataStore).setBoolean(eq(RemoveAnimationsPreference.KEY), eq(true))
        verify(metricsRule.metricsFeatureProvider)
            .changed(
                eq(SettingsEnums.SUW_ACCESSIBILITY_TOGGLE_SCREEN_REMOVE_ANIMATIONS),
                eq(RemoveAnimationsPreference.KEY),
                eq(1),
            )
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onItemSelected_withMockStore_togglesSwitchState() {
        mockSwitchItem.stub { on { isChecked } doReturn true }
        mockDataStore.stub { on { getBoolean(RemoveAnimationsPreference.KEY) } doReturn true }

        controllerWithMockStore.onItemSelected(mock())

        verify(mockDataStore).setBoolean(RemoveAnimationsPreference.KEY, false)
        verify(metricsRule.metricsFeatureProvider)
            .changed(
                eq(SettingsEnums.SUW_ACCESSIBILITY_TOGGLE_SCREEN_REMOVE_ANIMATIONS),
                eq(RemoveAnimationsPreference.KEY),
                eq(0),
            )
    }

    @Test
    @DisableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun bindData_flagDisabled_itemIsNotVisible() {
        controller.bindData(item)

        assertThat(item.isVisible()).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun xmlItem_hasExpectedTitleAndSummary() {
        val item =
            ItemInflater(context)
                .inflate(R.xml.accessibility_suw_screen_items)
                .findItemById(R.id.remove_animations_in_suw) as SwitchItem

        assertThat(item.title.toString())
            .isEqualTo(context.getString(R.string.accessibility_disable_animations))
        assertThat(item.summary.toString())
            .isEqualTo(context.getString(R.string.accessibility_disable_animations_summary))
    }
}
