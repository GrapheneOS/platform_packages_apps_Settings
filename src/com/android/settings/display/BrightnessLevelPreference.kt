/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.android.settings.display

import android.app.Activity
import android.app.ActivityOptions
import android.app.settings.SettingsEnums.ACTION_BRIGHTNESS_LEVEL
import android.content.Context
import android.content.Intent
import android.content.Intent.ACTION_SHOW_BRIGHTNESS_DIALOG
import android.content.Intent.EXTRA_BRIGHTNESS_DIALOG_IS_FULL_WIDTH
import android.content.Intent.EXTRA_BRIGHTNESS_DIALOG_WINDOW_TOKEN
import android.hardware.display.DisplayManager
import android.hardware.display.DisplayManager.DisplayListener
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings.System
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.contract.KEY_BRIGHTNESS_LEVEL
import com.android.settings.core.SettingsBaseActivity
import com.android.settings.metrics.PreferenceActionMetricsProvider
import com.android.settings.restriction.PreferenceRestrictionMixin
import com.android.settingslib.RestrictedPreference
import com.android.settingslib.datastore.AbstractKeyedDataObservable
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.Permissions
import com.android.settingslib.datastore.SettingsSystemStore
import com.android.settingslib.metadata.IntRangeValuePreference
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceChangeReason
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceSummaryProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.preference.PreferenceBinding
import com.android.settingslib.transition.SettingsTransitionHelper
import com.android.systemui.shared.Flags.brightnessDialogOnSystemUser
import com.android.systemui.shared.Flags.brightnessSystemUiDialog
import java.math.BigDecimal
import java.text.NumberFormat

// LINT.IfChange
class BrightnessLevelPreference :
    IntRangeValuePreference,
    PreferenceBinding,
    PreferenceRestrictionMixin,
    PreferenceActionMetricsProvider,
    PreferenceSummaryProvider,
    Preference.OnPreferenceClickListener,
    PreferenceAvailabilityProvider {

    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.brightness_purpose

    override val title: Int
        get() = R.string.brightness

    override val keywords: Int
        get() = R.string.keywords_display_brightness_level

    override val preferenceActionMetrics: Int
        get() = ACTION_BRIGHTNESS_LEVEL

    override fun tags(context: Context) = arrayOf(KEY_BRIGHTNESS_LEVEL)

    override fun getSummary(context: Context): CharSequence? =
        NumberFormat.getPercentInstance()
            .format(
                context.displayManager.getBrightness(
                    context.display?.displayId ?: android.view.Display.DEFAULT_DISPLAY,
                    DisplayManager.BRIGHTNESS_UNIT_PERCENTAGE,
                ) / 100.0
            )

    override fun getEnabledDescription(): String =
        "This setting must not be restricted by a device administrator."

    override fun getEnabledStability() = PreconditionStability.UNSTABLE

    override fun isEnabled(context: Context) = super<PreferenceRestrictionMixin>.isEnabled(context)

    override val restrictionKeys
        get() = arrayOf(UserManager.DISALLOW_CONFIG_BRIGHTNESS)

    override val useAdminDisabledSummary: Boolean
        get() = true

    override fun intent(context: Context): Intent? =
        Intent(ACTION_SHOW_BRIGHTNESS_DIALOG)
            .setPackage(Utils.SYSTEMUI_PACKAGE_NAME)
            .putExtra(
                SettingsBaseActivity.EXTRA_PAGE_TRANSITION_TYPE,
                SettingsTransitionHelper.TransitionType.TRANSITION_NONE,
            )
            .putExtra(EXTRA_BRIGHTNESS_DIALOG_IS_FULL_WIDTH, true)
            .putExtras(
                Bundle().apply {
                    putBinder(
                        EXTRA_BRIGHTNESS_DIALOG_WINDOW_TOKEN,
                        (context as? Activity)?.window?.decorView?.windowToken,
                    )
                }
            )

    override fun createWidget(context: Context) = RestrictedPreference(context)

    override fun bind(preference: Preference, metadata: PreferenceMetadata) {
        super.bind(preference, metadata)
        preference.onPreferenceClickListener = this
        preference.isPersistent = false
    }

    // Note that we *currently* use restricted APIs to obtain the brightness value, but the
    // brightness value itself is not data that requires permission restriction (as evidence this
    // value is already available via the summary field). As long as we only
    // expose the brightness value and not the other data obtained from BrightnessInfo, we do not
    // require a permission control to obtain this value. A new API is in the works for Brightness
    // that we can later migrate to that doesn't use any of these permission controls.
    // Reference ticket: b/388557367
    override fun getReadPermissions(context: Context) = Permissions.EMPTY

    override fun getWritePermissions(context: Context) = Permissions.EMPTY

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override val supportsWrite = true
    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    override fun storage(context: Context): KeyValueStore = BrightnessStorage(context)

    override fun getMinValue(context: Context) = 0

    override fun getMaxValue(context: Context) = 100

    override fun getUnitOfMeasurement() = "percentage"

    private class BrightnessStorage(private val context: Context) :
        AbstractKeyedDataObservable<String>(),
        KeyValueStore,
        KeyedObserver<String>,
        DisplayListener {

        override fun contains(key: String) = key == KEY

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> getValue(key: String, valueType: Class<T>) =
            BigDecimal(
                    context.displayManager
                        .getBrightness(
                            context.display?.displayId ?: android.view.Display.DEFAULT_DISPLAY,
                            DisplayManager.BRIGHTNESS_UNIT_PERCENTAGE,
                        )
                        .toDouble()
                )
                .setScale(0, NumberFormat.getPercentInstance().roundingMode)
                .toInt() as T

        override fun <T : Any> setValue(key: String, valueType: Class<T>, value: T?) {
            if (value is Int) {
                context.displayManager.setBrightness(
                    context.display?.displayId ?: android.view.Display.DEFAULT_DISPLAY,
                    value.toFloat(),
                    DisplayManager.BRIGHTNESS_UNIT_PERCENTAGE,
                )
            }
        }

        override fun onFirstObserverAdded() {
            SettingsSystemStore.get(context)
                .addObserver(System.SCREEN_AUTO_BRIGHTNESS_ADJ, this, HandlerExecutor.main)

            context.displayManager.registerDisplayListener(
                this,
                HandlerExecutor.main,
                DisplayManager.EVENT_TYPE_DISPLAY_BRIGHTNESS,
            )
        }

        override fun onLastObserverRemoved() {
            SettingsSystemStore.get(context).removeObserver(System.SCREEN_AUTO_BRIGHTNESS_ADJ, this)

            context.displayManager.unregisterDisplayListener(this)
        }

        override fun onKeyChanged(key: String, reason: Int) {
            notifyChange(KEY, reason)
        }

        override fun onDisplayAdded(displayId: Int) {}

        override fun onDisplayRemoved(displayId: Int) {}

        override fun onDisplayChanged(displayId: Int) {
            notifyChange(KEY, PreferenceChangeReason.STATE)
        }
    }

    override fun onPreferenceClick(preference: Preference): Boolean {
        val context = preference.context
        val options =
            ActivityOptions.makeCustomAnimation(
                context,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )
        if (brightnessDialogOnSystemUser()) {
            if (brightnessSystemUiDialog()) {
                val intent = intent(context)!!
                intent.addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                context.sendBroadcastAsUser(intent, UserHandle.SYSTEM)
            } else {
                options.setOverrideTaskTransition(true)
                context.startActivityAsUser(
                    intent(context)!!,
                    options.toBundle(),
                    UserHandle.SYSTEM,
                )
            }
        } else {
            context.startActivityForResult(preference.key, intent(context), 0, options.toBundle())
        }
        return true
    }

    override val availabilityDescription = "The default display must be internal."

    override fun getAvailabilityStability() = PreconditionStability.UNSTABLE

    override fun isAvailable(context: Context) = context.isBrightnessLevelSettingsAvailable

    companion object {
        const val KEY = "brightness"

        private val Context.displayManager: DisplayManager
            get() = getSystemService(DisplayManager::class.java)!!
    }
}
// LINT.ThenChange(BrightnessLevelPreferenceController.java)
