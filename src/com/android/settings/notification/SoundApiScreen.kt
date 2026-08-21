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

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.media.AudioManager
import android.os.Vibrator
import android.provider.Settings.Secure
import android.util.Log
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.bluetooth.Utils as BluetoothUtils
import com.android.settings.flags.Flags
import com.android.settingslib.Utils as SettingsLibUtils
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.media.LocalMediaManager
import com.android.settingslib.media.PhoneMediaDevice
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.AnyString

// LINT.IfChange
@ProvidePreferenceScreen(SoundApiScreen.KEY)
class SoundApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SOUND,
        fragment = SoundSettings::class,
        purpose = R.string.sound_screen_purpose_api,
        alreadyPartiallyMigrated = SoundScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        preference(
            key = "prf_vibrate_icon_enabled",
            purpose = R.string.sound_always_show_vibration_icon_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.sound_vibration_precondition) {
                if (context.isVibrationAvailable()) {
                    Allowed
                } else {
                    HardwareUnsupported(R.string.sound_vibration_hardware_unsupported)
                }
            }

            precondition(R.string.enterprise_lock_task_system_info_precondition) {
                val admin =
                    Utils.checkIfLockTaskFeatureDisabled(
                        context,
                        DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO,
                        userId,
                    )
                if (admin != null) {
                    EnterpriseRestriction(R.string.disabled_by_admin_summary_text)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    Secure.getInt(
                        context.contentResolver,
                        Secure.STATUS_BAR_SHOW_VIBRATE_ICON,
                        0, // Default off
                    ) != 0
                }
            }

            set {
                execute { value ->
                    Secure.putInt(
                        context.contentResolver,
                        Secure.STATUS_BAR_SHOW_VIBRATE_ICON,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        preference(
            key = KEY_MEDIA_OUTPUT,
            purpose = R.string.media_output_purpose,
            type = AnyString,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            precondition(R.string.sound_media_output_precondition) {
                if (
                    PhoneMediaDevice.inputRoutingEnabledAndIsDesktop(context) ||
                        !SettingsLibUtils.isAudioModeOngoingCall(context)
                ) {
                    Allowed
                } else {
                    Custom(R.string.sound_media_output_unsupported, stability = Stability.UNSTABLE)
                }
            }

            get {
                permissions(BLUETOOTH_CONNECT)
                execute {
                    val audioManager = context.getSystemService(AudioManager::class.java)
                    val audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL

                    if (context.isDeviceBroadcasting()) {
                        context.getString(R.string.media_output_audio_sharing)
                    } else {
                        val localMediaManager =
                            try {
                                LocalMediaManager(context, null)
                            } catch (e: Exception) {
                                Log.e(TAG, "LocalMediaManager: error message: ${e.message} ")
                                null
                            }
                        val connectedDeviceName = localMediaManager?.currentConnectedDevice?.name
                        val activeBluetoothDeviceName =
                            findActiveBluetoothDevice(context, audioMode)?.alias
                        val defaultSummary =
                            context.getString(R.string.media_output_default_summary)

                        connectedDeviceName ?: activeBluetoothDeviceName ?: defaultSummary
                    }
                }
            }
        }
    }

    private fun Context.isVibrationAvailable(): Boolean {
        return getSystemService(Vibrator::class.java)?.hasVibrator() ?: false
    }

    private fun Context.isDeviceBroadcasting(): Boolean {
        if (!com.android.settingslib.flags.Flags.enableLeAudioSharing()) {
            return false
        }
        val localBluetoothManager = BluetoothUtils.getLocalBtManager(this)
        val profileManager = localBluetoothManager?.profileManager
        val broadcastProfile = profileManager?.leAudioBroadcastProfile
        return broadcastProfile?.isEnabled(null) == true
    }

    private fun findActiveBluetoothDevice(context: Context, audioMode: Int): BluetoothDevice? {
        val localBluetoothManager = BluetoothUtils.getLocalBtManager(context)
        val profileManager = localBluetoothManager?.profileManager

        if (audioMode == AudioManager.MODE_NORMAL) {
            val connectedA2dpDevices: List<BluetoothDevice> =
                getConnectedA2dpDevices(profileManager)
            val connectedHADevices: List<BluetoothDevice> =
                getConnectedHearingAidDevices(profileManager)
            val connectedLeAudioDevices: List<BluetoothDevice> =
                getConnectedLeAudioDevices(localBluetoothManager, profileManager)

            if (
                connectedA2dpDevices.isNotEmpty() ||
                    connectedHADevices.isNotEmpty() ||
                    connectedLeAudioDevices.isNotEmpty()
            ) {
                return findActiveDevice(profileManager)
            }
        }
        return null
    }

    private fun getConnectedA2dpDevices(
        profileManager: LocalBluetoothProfileManager?
    ): List<BluetoothDevice> = profileManager?.a2dpProfile?.connectedDevices ?: emptyList()

    private fun getConnectedHearingAidDevices(
        profileManager: LocalBluetoothProfileManager?
    ): List<BluetoothDevice> {
        val hapProfile = profileManager?.hearingAidProfile ?: return emptyList()

        return hapProfile.connectedDevices
            .filter { it.isConnected }
            .distinctBy { hapProfile.getHiSyncId(it) }
    }

    private fun getConnectedLeAudioDevices(
        localBluetoothManager: LocalBluetoothManager?,
        profileManager: LocalBluetoothProfileManager?,
    ): List<BluetoothDevice> {
        val leAudioProfile = profileManager?.leAudioProfile ?: return emptyList()
        val devicesFromProfile = leAudioProfile.connectedDevices ?: return emptyList()

        return devicesFromProfile.filter { device ->
            device != null &&
                device.isConnected &&
                isDeviceInCachedList(device, localBluetoothManager)
        }
    }

    private fun isDeviceInCachedList(
        device: BluetoothDevice?,
        localBluetoothManager: LocalBluetoothManager?,
    ): Boolean {
        if (device == null || localBluetoothManager == null) {
            return false
        }
        val cachedDevices = localBluetoothManager.cachedDeviceManager.cachedDevicesCopy
        return cachedDevices.any { it.device == device }
    }

    private fun findActiveDevice(profileManager: LocalBluetoothProfileManager?): BluetoothDevice? {
        return findActiveHearingAidDevice(profileManager)
            ?: findActiveLeAudioDevice(profileManager)
            ?: profileManager?.a2dpProfile?.activeDevice
    }

    private fun findActiveHearingAidDevice(
        profileManager: LocalBluetoothProfileManager?
    ): BluetoothDevice? {
        val hearingAidProfile = profileManager?.hearingAidProfile ?: return null
        val activeDevices = hearingAidProfile.activeDevices
        return activeDevices?.firstOrNull { it != null }
    }

    private fun findActiveLeAudioDevice(
        profileManager: LocalBluetoothProfileManager?
    ): BluetoothDevice? {
        return profileManager?.leAudioProfile?.activeDevices?.firstOrNull()
    }

    companion object {
        const val KEY = "api_sound_screen"
        private const val TAG = "SoundApiScreen"
        const val KEY_MEDIA_OUTPUT = "prf_media_output"
    }
}
// LINT.ThenChange(VibrateIconPreferenceController.java,
//                 com/android/settings/sound/MediaOutputPreferenceController.java)
