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

package com.android.settings.accessibility.hearingdevices.ui

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_PRIVILEGED
import android.content.Context
import com.android.settings.R
import com.android.settings.accessibility.Flags as A11yFlag
import com.android.settings.accessibility.hearingdevices.data.ConnectedHearingDeviceAddress
import com.android.settings.accessibility.hearingdevices.data.HearingDevicePreset
import com.android.settings.accessibility.hearingdevices.getCachedDevice
import com.android.settings.bluetooth.BluetoothDeviceDetailsFragment
import com.android.settings.bluetooth.Utils
import com.android.settings.flags.Flags as SettingsFlag
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.bluetooth.hearingdevices.AmbientVolumeController
import com.android.settingslib.bluetooth.hearingdevices.PresetController
import com.android.settingslib.bluetooth.hearingdevices.metrics.HearingDeviceLocalDataManager.Data.INVALID_VOLUME
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel.Companion.NO_SENSITIVITY
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.types.PercentageInt

/**
 * The [PreferencesApiScreen] for hearing device control.
 *
 * This screen allows users to manage presets and ambient volume for a specific hearing device.
 */
@ProvidePreferenceScreen(HearingDeviceControlApiScreen.KEY, parameterized = true)
class HearingDeviceControlApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ACCESSIBILITY,
        fragment = BluetoothDeviceDetailsFragment::class,
        purpose = R.string.hearing_device_control_purpose,
    ) {

    private var bluetoothManager: LocalBluetoothManager? = null
    private var profileManager: LocalBluetoothProfileManager? = null
    private var presetController: PresetController? = null
    private var ambientVolumeController: AmbientVolumeController? = null

    private fun getBluetoothManager(context: Context): LocalBluetoothManager? =
        bluetoothManager ?: Utils.getLocalBtManager(context).also { bluetoothManager = it }

    private fun getProfileManager(context: Context): LocalBluetoothProfileManager? =
        profileManager ?: getBluetoothManager(context)?.profileManager.also { profileManager = it }

    private fun getPresetController(context: Context): PresetController? =
        presetController
            ?: getProfileManager(context)?.let { pm ->
                PresetController(pm, null as PresetController.PresetControlCallback?).also {
                    presetController = it
                }
            }

    private fun getAmbientVolumeController(context: Context): AmbientVolumeController? =
        ambientVolumeController
            ?: getProfileManager(context)?.let { pm ->
                AmbientVolumeController(pm, null).also { ambientVolumeController = it }
            }

    init {
        flag { SettingsFlag.catalystMigration26q3() && A11yFlag.hearingDeviceControlApiScreen() }
        parameters {
            parameter(
                name = PARAM_BT_ADDRESS,
                purpose = R.string.hearing_device_bluetooth_address_purpose,
                type = ConnectedHearingDeviceAddress,
            )
            prepareScreenExtras { extras ->
                extras.putString(PARAM_BT_ADDRESS, parameters[PARAM_BT_ADDRESS])
            }
        }

        preference(
            key = KEY_PRESET,
            purpose = R.string.hearing_device_preset_purpose,
            type = HearingDevicePreset,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(NO_SENSITIVITY)
            permissions(BLUETOOTH_CONNECT and BLUETOOTH_PRIVILEGED)
            precondition(R.string.hearing_device_preset_control_preconditions) {
                val address = parameters[PARAM_BT_ADDRESS] ?: return@precondition BT_ADDRESS_MISSING
                val device =
                    getBluetoothManager(context)?.getCachedDevice(address)
                        ?: return@precondition DEVICE_NOT_FOUND
                val presetController =
                    getPresetController(context) ?: return@precondition CONTROL_NOT_SUPPORTED

                if (presetController.isConnectedToHap(device.device)) {
                    Allowed
                } else {
                    CONTROL_NOT_SUPPORTED
                }
            }
            get {
                execute {
                    val address =
                        parameters[PARAM_BT_ADDRESS]
                            ?: error(
                                context.getString(
                                    R.string.hearing_device_control_bt_address_missing
                                )
                            )
                    val device =
                        getBluetoothManager(context)?.getCachedDevice(address)
                            ?: error(
                                context.getString(R.string.hearing_device_control_device_not_found)
                            )
                    val controller =
                        getPresetController(context)
                            ?: error(context.getString(R.string.hearing_device_control_unsupported))

                    val activeIndex = controller.getActivePreset(device.device)
                    val activePresetInfo =
                        controller.getPresetInfos(device.device).firstOrNull {
                            it.index == activeIndex
                        }
                            ?: error(
                                context.getString(R.string.hearing_device_control_preset_not_found)
                            )

                    activePresetInfo.name.lowercase()
                }
            }
            set {
                valuePrecondition(R.string.hearing_device_preset_control_value_preconditions) {
                    requestedPresetName ->
                    val address =
                        parameters[PARAM_BT_ADDRESS] ?: return@valuePrecondition BT_ADDRESS_MISSING
                    val device =
                        getBluetoothManager(context)?.getCachedDevice(address)
                            ?: return@valuePrecondition DEVICE_NOT_FOUND
                    val controller =
                        getPresetController(context)
                            ?: return@valuePrecondition CONTROL_NOT_SUPPORTED

                    val hasName =
                        controller.getPresetInfos(device.device).any {
                            it.name.lowercase() == requestedPresetName
                        }
                    if (hasName) Allowed else PRESET_NOT_FOUND
                }
                execute { targetName ->
                    val address =
                        parameters[PARAM_BT_ADDRESS]
                            ?: error(
                                context.getString(
                                    R.string.hearing_device_control_bt_address_missing
                                )
                            )
                    val device =
                        getBluetoothManager(context)?.getCachedDevice(address)
                            ?: error(
                                context.getString(R.string.hearing_device_control_device_not_found)
                            )
                    val controller =
                        getPresetController(context)
                            ?: error(context.getString(R.string.hearing_device_control_unsupported))

                    val index =
                        controller
                            .getPresetInfos(device.device)
                            .firstOrNull { it.name.lowercase() == targetName }
                            ?.index
                            ?: error(
                                context.getString(R.string.hearing_device_control_preset_not_found)
                            )

                    controller.selectPreset(device.device, index)
                }
            }
        }

        preference(
            key = KEY_AMBIENT_VOLUME,
            purpose = R.string.hearing_device_ambient_volume_purpose,
            type = PercentageInt,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(NO_SENSITIVITY)
            permissions(BLUETOOTH_CONNECT and BLUETOOTH_PRIVILEGED)
            precondition(R.string.hearing_device_ambient_volume_control_preconditions) {
                val address = parameters[PARAM_BT_ADDRESS] ?: return@precondition BT_ADDRESS_MISSING
                val device =
                    getBluetoothManager(context)?.getCachedDevice(address)
                        ?: return@precondition DEVICE_NOT_FOUND
                val ambientVolumeController =
                    getAmbientVolumeController(context) ?: return@precondition CONTROL_NOT_SUPPORTED
                if (ambientVolumeController.isAmbientControlAvailable(device.device)) {
                    Allowed
                } else {
                    CONTROL_NOT_SUPPORTED
                }
            }
            get {
                execute {
                    val address =
                        parameters[PARAM_BT_ADDRESS]
                            ?: error(
                                context.getString(
                                    R.string.hearing_device_control_bt_address_missing
                                )
                            )
                    val device =
                        getBluetoothManager(context)?.getCachedDevice(address)
                            ?: error(
                                context.getString(R.string.hearing_device_control_device_not_found)
                            )
                    val controller =
                        getAmbientVolumeController(context)
                            ?: error(context.getString(R.string.hearing_device_control_unsupported))

                    val min = controller.getAmbientMin(device.device)
                    val max = controller.getAmbientMax(device.device)
                    val current = controller.getAmbient(device.device)
                    if (min == INVALID_VOLUME || max == INVALID_VOLUME || max <= min) {
                        error(
                            context.getString(R.string.hearing_device_control_invalid_volume_range)
                        )
                    }
                    if (current == INVALID_VOLUME) {
                        error(context.getString(R.string.hearing_device_control_invalid_volume))
                    }

                    val percentage =
                        ((current - min).toFloat() / (max - min).toFloat() * 100).toInt()
                    percentage.coerceIn(0, 100)
                }
            }
            set {
                execute { percentValue ->
                    val address =
                        parameters[PARAM_BT_ADDRESS]
                            ?: error(
                                context.getString(
                                    R.string.hearing_device_control_bt_address_missing
                                )
                            )
                    val device =
                        getBluetoothManager(context)?.getCachedDevice(address)
                            ?: error(
                                context.getString(R.string.hearing_device_control_device_not_found)
                            )
                    val controller =
                        getAmbientVolumeController(context)
                            ?: error(context.getString(R.string.hearing_device_control_unsupported))

                    val min = controller.getAmbientMin(device.device)
                    val max = controller.getAmbientMax(device.device)
                    if (min == INVALID_VOLUME || max == INVALID_VOLUME || max <= min) {
                        error(
                            context.getString(R.string.hearing_device_control_invalid_volume_range)
                        )
                    }

                    val calculatedValue = min + ((max - min) * (percentValue / 100f)).toInt()
                    val ambientValue = calculatedValue.coerceIn(min, max)
                    controller.setAmbient(device.device, ambientValue)
                }
            }
        }
    }

    companion object {
        const val KEY = "hearing_device_control"
        const val PARAM_BT_ADDRESS = "device_address"
        const val KEY_AMBIENT_VOLUME = "prf_hearing_device_ambient_volume"
        const val KEY_PRESET = "prf_hearing_device_preset"

        private val BT_ADDRESS_MISSING =
            Custom(
                reason = R.string.hearing_device_control_bt_address_missing,
                stability = PreconditionStability.UNSTABLE,
            )
        private val DEVICE_NOT_FOUND =
            Custom(
                reason = R.string.hearing_device_control_device_not_found,
                stability = PreconditionStability.UNSTABLE,
            )
        private val CONTROL_NOT_SUPPORTED =
            Custom(
                reason = R.string.hearing_device_control_unsupported,
                stability = PreconditionStability.UNSTABLE,
            )
        private val PRESET_NOT_FOUND =
            Custom(
                reason = R.string.hearing_device_control_preset_not_found,
                stability = PreconditionStability.UNSTABLE,
            )
    }
}
