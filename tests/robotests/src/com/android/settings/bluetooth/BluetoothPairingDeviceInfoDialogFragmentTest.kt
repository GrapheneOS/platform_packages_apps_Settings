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

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.DialogInterface
import android.media.AudioManager
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_CARKIT
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_GLASSES
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_HEADPHONES
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_HEARING_AID
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_OTHER
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_SPEAKER
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_WATCH
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragment
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.hamcrest.Matchers.not
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1080dp-h2000dp")
class BluetoothPairingDeviceInfoDialogFragmentTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fakeDeviceAddress = "00:11:22:33:FF:EE"
    private val mockAudioManager: AudioManager = mock()

    private val deviceTypeToStringRes =
        mapOf(
            AUDIO_DEVICE_CATEGORY_HEADPHONES to
                R.string.bluetooth_details_audio_device_type_headphones,
            AUDIO_DEVICE_CATEGORY_CARKIT to R.string.bluetooth_details_audio_device_type_carkit,
            AUDIO_DEVICE_CATEGORY_SPEAKER to R.string.bluetooth_details_audio_device_type_speaker,
            AUDIO_DEVICE_CATEGORY_HEARING_AID to
                R.string.bluetooth_details_audio_device_type_hearing_aid,
            AUDIO_DEVICE_CATEGORY_WATCH to R.string.bluetooth_details_audio_device_type_watch,
            AUDIO_DEVICE_CATEGORY_GLASSES to R.string.bluetooth_details_audio_device_type_glasses,
            AUDIO_DEVICE_CATEGORY_OTHER to R.string.bluetooth_details_audio_device_type_other,
        )

    @Before
    fun setUp() {
        context.setTheme(
            androidx.appcompat.R.style.Theme_AppCompat
        ) // Use Settings theme for dialogs
        val application = ApplicationProvider.getApplicationContext<Application>()
        val shadowApplication = shadowOf(application)
        shadowApplication.setSystemService(Context.AUDIO_SERVICE, mockAudioManager)

        // Default mock response
        whenever(mockAudioManager.getBluetoothAudioDeviceCategory(fakeDeviceAddress)) doReturn
            AUDIO_DEVICE_CATEGORY_OTHER
    }

    private fun launchDialogFragment(
        finishOnDismiss: Boolean = true
    ): FragmentScenario<BluetoothPairingDeviceInfoDialogFragment> {
        val fragmentArgs =
            Bundle().apply {
                putParcelable(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothAdapter.getDefaultAdapter().getRemoteDevice(fakeDeviceAddress),
                )
                putBoolean(
                    BluetoothPairingDeviceInfoDialogFragment.ARG_FINISH_ON_DISMISS,
                    finishOnDismiss,
                )
            }
        val scenario =
            launchFragment<BluetoothPairingDeviceInfoDialogFragment>(
                fragmentArgs = fragmentArgs,
                themeResId = androidx.appcompat.R.style.Theme_AppCompat,
            )
        ShadowLooper.idleMainLooper() // Ensure dialog is shown
        return scenario
    }

    @Test
    fun dialogCreation_showsCorrectTitleAndSubtitle() {
        launchDialogFragment().use {
            onView(withText(R.string.bluetooth_pairing_device_type_info_title))
                .inRoot(isDialog())
                .check(matches(isDisplayed()))
            onView(withText(R.string.bluetooth_pairing_device_type_info_subtitle))
                .inRoot(isDialog())
                .check(matches(isDisplayed()))
        }
    }

    @Test
    fun dialogCreation_showsSaveAndCancelButtons() {
        launchDialogFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val dialog = fragment.dialog as? AlertDialog
                assertThat(dialog).isNotNull()

                val buttonSave = dialog?.getButton(DialogInterface.BUTTON_POSITIVE)
                val buttonCancel = dialog?.getButton(DialogInterface.BUTTON_NEGATIVE)

                assertThat(buttonSave).isNotNull()
                assertThat(buttonCancel).isNotNull()
                assertThat(buttonSave?.text).isEqualTo(context.getString(R.string.save))
                assertThat(buttonCancel?.text).isEqualTo(context.getString(R.string.cancel))
            }
        }
    }

    @Test
    fun dialogCreation_populatesItemsWithAllTypes() {
        launchDialogFragment().use {
            deviceTypeToStringRes.values.forEach { stringResId ->
                onView(withText(stringResId))
                    .inRoot(isDialog())
                    .perform(scrollTo())
                    .check(matches(isDisplayed()))
            }
        }
    }

    @Test
    fun initialSelection_isOther_whenAudioManagerReturnsUnknown() {
        whenever(mockAudioManager.getBluetoothAudioDeviceCategory(fakeDeviceAddress)) doReturn
            AUDIO_DEVICE_CATEGORY_OTHER

        launchDialogFragment().use {
            ShadowLooper.idleMainLooper() // Ensure dialog is fully created
            verifyItemChecked(R.string.bluetooth_details_audio_device_type_other, true)
        }
    }

    @Test
    fun initialSelection_isSpeaker_whenAudioManagerReturnsSpeaker() {
        whenever(mockAudioManager.getBluetoothAudioDeviceCategory(fakeDeviceAddress)) doReturn
            AUDIO_DEVICE_CATEGORY_SPEAKER

        launchDialogFragment().use {
            ShadowLooper.idleMainLooper() // Ensure dialog is fully created
            verifyItemChecked(R.string.bluetooth_details_audio_device_type_speaker, true)
        }
    }

    @Test
    fun radioButtonClick_updatesSelection() {
        launchDialogFragment().use {
            val headphonesText =
                context.getString(R.string.bluetooth_details_audio_device_type_headphones)
            val speakerText =
                context.getString(R.string.bluetooth_details_audio_device_type_speaker)

            // Click Headphones
            onView(withText(headphonesText)).inRoot(isDialog()).perform(scrollTo(), click())
            verifyItemChecked(R.string.bluetooth_details_audio_device_type_headphones, true)
            verifyItemChecked(R.string.bluetooth_details_audio_device_type_speaker, false)

            // Click Speaker
            onView(withText(speakerText)).inRoot(isDialog()).perform(scrollTo(), click())
            verifyItemChecked(R.string.bluetooth_details_audio_device_type_speaker, true)
            verifyItemChecked(R.string.bluetooth_details_audio_device_type_headphones, false)
        }
    }

    @Test
    fun cancelButton_dismissesDialog() {
        launchDialogFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val dialog = fragment.dialog
                assertThat(dialog).isNotNull()
                assertThat(dialog?.isShowing).isTrue()

                onView(withText(R.string.cancel)).inRoot(isDialog()).perform(scrollTo(), click())
                ShadowLooper.idleMainLooper()

                assertThat(dialog).isNotNull()
                assertThat(dialog?.isShowing).isFalse()
            }
        }
    }

    // Tests for save button click with each option
    @Test
    fun saveButton_whenHeadphonesSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_headphones,
            AUDIO_DEVICE_CATEGORY_HEADPHONES,
        )
    }

    @Test
    fun saveButton_whenCarkitSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_carkit,
            AUDIO_DEVICE_CATEGORY_CARKIT,
        )
    }

    @Test
    fun saveButton_whenSpeakerSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_speaker,
            AUDIO_DEVICE_CATEGORY_SPEAKER,
        )
    }

    @Test
    fun saveButton_whenHearingAidSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_hearing_aid,
            AUDIO_DEVICE_CATEGORY_HEARING_AID,
        )
    }

    @Test
    fun saveButton_whenWatchSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_watch,
            AUDIO_DEVICE_CATEGORY_WATCH,
        )
    }

    @Test
    fun saveButton_whenGlassesSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_glasses,
            AUDIO_DEVICE_CATEGORY_GLASSES,
        )
    }

    @Test
    fun saveButton_whenOtherSelected_dismissesDialog() {
        testSaveButtonAction(
            R.string.bluetooth_details_audio_device_type_other,
            AUDIO_DEVICE_CATEGORY_OTHER,
        )
    }

    @Test
    fun getAudioDeviceCategoryStringRes_returnsCorrectStringRes() {
        deviceTypeToStringRes.forEach { (category, stringRes) ->
            assertThat(
                    BluetoothPairingDeviceInfoDialogFragment.getAudioDeviceCategoryStringRes(
                        category
                    )
                )
                .isEqualTo(stringRes)
        }
    }

    private fun verifyItemChecked(stringResId: Int, checked: Boolean) {
        val matcher =
            if (checked) {
                matches(isChecked())
            } else {
                matches(not(isChecked()))
            }
        onView(withText(stringResId)).inRoot(isDialog()).check(matcher)
    }

    private fun testSaveButtonAction(stringResId: Int, expectedCategory: Int) {
        launchDialogFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val dialog = fragment.dialog
                assertThat(dialog).isNotNull()
                assertThat(dialog?.isShowing).isTrue()

                val typeText = context.getString(stringResId)

                // Select the item
                onView(withText(typeText)).inRoot(isDialog()).perform(scrollTo(), click())
                verifyItemChecked(stringResId, true)

                // Click Save
                onView(withText(R.string.save)).inRoot(isDialog()).perform(scrollTo(), click())
                ShadowLooper.idleMainLooper()

                // Verify AudioManager was called with the correct category
                verify(mockAudioManager)
                    .setBluetoothAudioDeviceCategory(fakeDeviceAddress, expectedCategory)

                assertThat(dialog).isNotNull()
                assertThat(dialog?.isShowing).isFalse()
            }
        }
    }

    @Test
    fun dialog_isCancelable_andCanceledOnTouchOutside() {
        launchDialogFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val dialog = fragment.dialog as? AlertDialog
                assertThat(dialog).isNotNull()
                assertThat(fragment.isCancelable).isTrue()
                val shadowDialog = shadowOf(dialog)
                assertThat(shadowDialog.isCancelableOnTouchOutside).isTrue()
            }
        }
    }

    @Test
    fun dismissDialog_whenFinishOnDismissTrue_finishesActivity() {
        launchDialogFragment(finishOnDismiss = true).use { scenario ->
            scenario.onFragment { fragment ->
                val activity = fragment.activity
                assertThat(activity?.isFinishing).isFalse()

                fragment.dismiss()
                ShadowLooper.idleMainLooper()

                assertThat(activity?.isFinishing).isTrue()
            }
        }
    }

    @Test
    fun dismissDialog_whenFinishOnDismissFalse_doesNotFinishActivity() {
        launchDialogFragment(finishOnDismiss = false).use { scenario ->
            scenario.onFragment { fragment ->
                val activity = fragment.activity
                assertThat(activity?.isFinishing).isFalse()

                fragment.dismiss()
                ShadowLooper.idleMainLooper()

                assertThat(activity?.isFinishing).isFalse()
            }
        }
    }

    @Test
    fun dialog_onRecreate_doesNotFinishActivity() {
        launchDialogFragment(finishOnDismiss = true).use { scenario ->
            scenario.onFragment { fragment ->
                val activity = fragment.activity
                assertThat(activity?.isFinishing).isFalse()
            }

            scenario.recreate()

            scenario.onFragment { fragment ->
                val activity = fragment.activity
                assertThat(activity?.isFinishing).isFalse()
                val dialog = fragment.dialog
                assertThat(dialog).isNotNull()
                assertThat(dialog?.isShowing).isTrue()
            }
        }
    }
}
