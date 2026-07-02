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

package com.android.settings.accessibility.textreading.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManagerGlobal
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.Display
import android.view.DisplayAdjustments
import android.view.DisplayInfo
import android.view.View
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.TextReadingPreferenceFragment.EntryPoint
import com.android.settings.accessibility.TooltipSliderPreference
import com.android.settings.accessibility.textreading.data.DisplaySizeDataStore
import com.android.settings.testutils.inflateViewHolder
import com.android.settings.testutils.setValueFromUser
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.display.DisplayDensityUtils
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.preference.createAndBindWidget
import com.android.settingslib.widget.SliderPreference
import com.google.android.setupcompat.util.WizardManagerHelper
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameters
import java.text.NumberFormat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestParameterInjector

/** Test for [DisplaySizePreference]. */
@RunWith(RobolectricTestParameterInjector::class)
class DisplaySizePreferenceTest {
    private lateinit var context: Context
    @EntryPoint private val entryPoint = EntryPoint.DISPLAY_SETTINGS
    private lateinit var preference: DisplaySizePreference
    private lateinit var dataStore: DisplaySizeDataStore
    private lateinit var preferenceManager: PreferenceManager
    private lateinit var preferenceScreen: PreferenceScreen
    private val displayInfo = DisplayInfo()

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        displayInfo.logicalWidth = 1080
        displayInfo.logicalHeight = 1920
        displayInfo.logicalDensityDpi = 420
        displayInfo.type = Display.TYPE_INTERNAL

        val displayManagerGlobal = mock<DisplayManagerGlobal>()
        val daj: DisplayAdjustments? = null
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        context =
            baseContext.createDisplayContext(
                Display(displayManagerGlobal, Display.DEFAULT_DISPLAY, displayInfo, daj)
            )
        displayManagerGlobal.stub {
            on { getDisplayInfo(Display.DEFAULT_DISPLAY) } doReturn displayInfo
        }

        val mockDisplayDensityUtils = mock<DisplayDensityUtils>()
        mockDisplayDensityUtils.stub {
            on { currentIndex } doReturn 2
            on { values } doReturn intArrayOf(300, 320, 420, 450, 480)
            on { defaultDensity } doReturn 420
        }

        dataStore = DisplaySizeDataStore(context, mockDisplayDensityUtils, entryPoint)
        preference = DisplaySizePreference(context, entryPoint, false, dataStore)
        preferenceManager = PreferenceManager(context)
        preferenceScreen = preferenceManager.createPreferenceScreen(context)
    }

    @Test
    fun getReadPermission_returnEmptyPermission() {
        assertThat(preference.getReadPermissions(context)).isEqualTo(Permissions.EMPTY)
    }

    @Test
    fun getWritePermissions_containsWriteSecureSettingsPermission() {
        assertThat(preference.getWritePermissions(context))
            .isEqualTo(Permissions.allOf(Manifest.permission.WRITE_SECURE_SETTINGS))
    }

    @Test
    fun getReadPermit_returnsAllow() {
        assertThat(preference.getReadPermit(context = context, callingPid = 0, callingUid = 0))
            .isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun getWritePermit_returnsAllow() {
        assertThat(preference.getWritePermit(context = context, callingPid = 0, callingUid = 0))
            .isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun getSensitivityLevel_returnsNoSensitivity() {
        assertThat(preference.sensitivityLevel).isEqualTo(SensitivityLevel.NO_SENSITIVITY)
    }

    @Test
    fun getDisplaySizePreview_initialStateMatchStorageData() {
        assertThat(preference.displaySizePreview.value).isEqualTo(dataStore.displaySizeData.value)
    }

    @Test
    fun verifyWidgetInitialState() {
        val sliderPreference =
            preference.createAndBindWidget<SliderPreference>(context, preferenceScreen)

        assertThat(sliderPreference.title.toString())
            .isEqualTo(context.getString(R.string.screen_zoom_title))
        assertThat(sliderPreference.summary.toString())
            .isEqualTo(context.getString(R.string.screen_zoom_short_summary))
        assertThat(sliderPreference.key).isEqualTo(DisplaySizePreference.KEY)
        assertThat(sliderPreference.value).isEqualTo(dataStore.displaySizeData.value.currentIndex)
    }

    @Test
    fun createWidget_notInSetupWizard_returnsSliderPreference() {
        val widget = preference.createWidget(context)

        assertThat(widget).isInstanceOf(SliderPreference::class.java)
        assertThat(widget).isNotInstanceOf(TooltipSliderPreference::class.java)
    }

    @Test
    fun createWidget_inSetupWizard_returnsTooltipSliderPreference() {
        val intent = Intent().apply { putExtra(WizardManagerHelper.EXTRA_IS_SETUP_FLOW, true) }
        val activity = Robolectric.buildActivity(Activity::class.java, intent).setup().get()

        val widget = preference.createWidget(activity)

        assertThat(widget).isInstanceOf(TooltipSliderPreference::class.java)
    }

    @Test
    fun getIncrementStep() {
        assertThat(preference.getIncrementStep(context)).isEqualTo(1)
    }

    @Test
    fun getMinValue() {
        assertThat(preference.getMinValue(context)).isEqualTo(0)
    }

    @Test
    fun getMaxValue() {
        assertThat(preference.getMaxValue(context))
            .isEqualTo(dataStore.displaySizeData.value.values.size - 1)
    }

    @Test
    fun isAvailable_internalDisplay() {
        displayInfo.type = Display.TYPE_INTERNAL
        assertThat(preference.isAvailable(context)).isTrue()
    }

    @Test
    fun isAvailable_externalDisplay() {
        displayInfo.type = Display.TYPE_EXTERNAL
        assertThat(preference.isAvailable(context)).isFalse()
    }

    @TestParameters(
        value =
            [
                "{index: 0, expectedPercentage: 71}",
                "{index: 1, expectedPercentage: 76}",
                "{index: 2, expectedPercentage: 100}",
                "{index: 3, expectedPercentage: 107}",
                "{index: 4, expectedPercentage: 114}",
            ]
    )
    @Test
    @EnableFlags(Flags.FLAG_ENABLE_DISPLAY_SIZE_SLIDER_STATE_DESCRIPTION)
    fun verifyWidget_stateDescription_isCorrect(index: Int, expectedPercentage: Int) {
        val sliderPreference =
            preference.createAndBindWidget<SliderPreference>(context, preferenceScreen)
        val slider =
            sliderPreference.run {
                inflateViewHolder()
                getSlider()!!
            }

        slider.setValueFromUser(index.toFloat())

        val expectedStateDesc =
            NumberFormat.getPercentInstance(context.resources.configuration.locales.get(0))
                .format(expectedPercentage / 100.0)
        assertThat(slider.stateDescription.toString()).isEqualTo(expectedStateDesc)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_DISPLAY_SIZE_SLIDER_STATE_DESCRIPTION)
    fun verifyWidget_stateDescription_flagDisabled_isNull() {
        val sliderPreference =
            preference.createAndBindWidget<SliderPreference>(context, preferenceScreen)

        val rootView = View.inflate(context, sliderPreference.layoutResource, null)
        val holder = PreferenceViewHolder.createInstanceForTests(rootView)
        sliderPreference.onBindViewHolder(holder)

        val slider = sliderPreference.getSlider()
        assertThat(slider).isNotNull()
        assertThat(slider!!.stateDescription).isNull()
    }
}
