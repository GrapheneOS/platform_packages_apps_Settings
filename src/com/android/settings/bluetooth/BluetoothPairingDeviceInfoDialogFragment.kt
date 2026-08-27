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

import android.Manifest
import android.app.Dialog
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothDevice
import android.media.AudioManager
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_CARKIT
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_GLASSES
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_HEADPHONES
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_HEARING_AID
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_OTHER
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_SPEAKER
import android.media.AudioManager.AUDIO_DEVICE_CATEGORY_WATCH
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AlertDialog
import com.android.settings.R
import com.android.settings.core.instrumentation.InstrumentedDialogFragment

class BluetoothPairingDeviceInfoDialogFragment : InstrumentedDialogFragment() {

    override fun getMetricsCategory(): Int {
        return SettingsEnums.DIALOG_BLUETOOTH_DEVICE_TYPE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
    }

    private var audioManager: AudioManager? = null
    private var selectedIndex: Int = -1

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_INDEX, selectedIndex)
    }

    private fun getAudioManager(): AudioManager? {
        return audioManager ?: context?.getSystemService(AudioManager::class.java)
    }

    @RequiresPermission(Manifest.permission.MODIFY_AUDIO_SETTINGS_PRIVILEGED)
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val initialDeviceType = getInitialDeviceType()
        Log.d(TAG, "initial: $initialDeviceType")

        val items = DEVICE_TYPE_MAPPING.map { getString(it.second) }.toTypedArray()
        val initialIndex =
            DEVICE_TYPE_MAPPING.indexOfFirst { it.first == initialDeviceType }.takeIf { it != -1 }
                ?: DEVICE_TYPE_MAPPING.indexOfFirst { it.first == AUDIO_DEVICE_CATEGORY_OTHER }

        // Restore selection from saved instance state if available (e.g. after rotation)
        selectedIndex =
            savedInstanceState?.getInt(KEY_SELECTED_INDEX, -1)?.takeIf { it != -1 } ?: initialIndex

        // Inflate the custom title header containing Title and Subtitle
        val headerView =
            LayoutInflater.from(context)
                .inflate(R.layout.bluetooth_pairing_device_info_dialog, null)

        val finishOnDismiss = arguments?.getBoolean(ARG_FINISH_ON_DISMISS, true) ?: true

        val builder =
            AlertDialog.Builder(context)
                .setCustomTitle(headerView)
                .setSingleChoiceItems(items, selectedIndex) { _, which -> selectedIndex = which }
                .setPositiveButton(R.string.save) { _, _ ->
                    val selectedType = DEVICE_TYPE_MAPPING[selectedIndex].first
                    writeDeviceTypeMetadata(selectedType)
                    dismiss()
                    if (finishOnDismiss) {
                        activity?.finish()
                    } else {
                        parentFragmentManager.setFragmentResult(
                            REQUEST_KEY_DEVICE_TYPE,
                            Bundle().apply { putInt(BUNDLE_KEY_DEVICE_TYPE, selectedType) },
                        )
                    }
                }
                .setNegativeButton(R.string.cancel) { _, _ ->
                    dismiss()
                    if (finishOnDismiss) {
                        activity?.finish()
                    }
                }

        val dialog = builder.create()
        dialog.setCanceledOnTouchOutside(false)
        return dialog
    }

    private fun getInitialDeviceType(): Int {
        val audioManager = getAudioManager() ?: return AUDIO_DEVICE_CATEGORY_OTHER
        val device =
            arguments?.getParcelable(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                ?: return AUDIO_DEVICE_CATEGORY_OTHER
        return audioManager.getBluetoothAudioDeviceCategory(device.address)
    }

    @RequiresPermission(Manifest.permission.MODIFY_AUDIO_SETTINGS_PRIVILEGED)
    private fun writeDeviceTypeMetadata(deviceType: Int) {
        val device =
            arguments?.getParcelable(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        if (device == null) {
            Log.d(TAG, "Unable to write to the metadata database because device is null")
            return
        }
        Log.d(TAG, "Writing device type: $deviceType for device: ${device.address}")
        getAudioManager()?.setBluetoothAudioDeviceCategory(device.address, deviceType)
    }

    companion object {
        const val TAG = "BTDeviceInfoDialogFrag"
        const val ARG_FINISH_ON_DISMISS = "finish_on_dismiss"
        const val REQUEST_KEY_DEVICE_TYPE = "request_key_device_type"
        const val BUNDLE_KEY_DEVICE_TYPE = "bundle_key_device_type"
        private const val KEY_SELECTED_INDEX = "key_selected_index"

        @JvmStatic
        fun getAudioDeviceCategoryStringRes(category: Int): Int {
            return DEVICE_TYPE_MAPPING.firstOrNull { it.first == category }?.second
                ?: R.string.bluetooth_details_audio_device_type_unknown
        }

        private val DEVICE_TYPE_MAPPING =
            listOf(
                AUDIO_DEVICE_CATEGORY_HEADPHONES to
                    R.string.bluetooth_details_audio_device_type_headphones,
                AUDIO_DEVICE_CATEGORY_CARKIT to R.string.bluetooth_details_audio_device_type_carkit,
                AUDIO_DEVICE_CATEGORY_SPEAKER to
                    R.string.bluetooth_details_audio_device_type_speaker,
                AUDIO_DEVICE_CATEGORY_HEARING_AID to
                    R.string.bluetooth_details_audio_device_type_hearing_aid,
                AUDIO_DEVICE_CATEGORY_WATCH to R.string.bluetooth_details_audio_device_type_watch,
                AUDIO_DEVICE_CATEGORY_GLASSES to
                    R.string.bluetooth_details_audio_device_type_glasses,
                AUDIO_DEVICE_CATEGORY_OTHER to R.string.bluetooth_details_audio_device_type_other,
            )

        @JvmStatic
        @JvmOverloads
        fun newInstance(
            device: BluetoothDevice,
            finishOnDismiss: Boolean = true,
        ): BluetoothPairingDeviceInfoDialogFragment {
            return BluetoothPairingDeviceInfoDialogFragment().apply {
                arguments =
                    Bundle().apply {
                        putParcelable(BluetoothDevice.EXTRA_DEVICE, device)
                        putBoolean(ARG_FINISH_ON_DISMISS, finishOnDismiss)
                    }
            }
        }
    }
}
