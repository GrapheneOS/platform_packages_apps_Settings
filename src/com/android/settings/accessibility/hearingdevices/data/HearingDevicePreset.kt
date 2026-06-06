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

package com.android.settings.accessibility.hearingdevices.data

import android.content.Context
import com.android.settings.R
import com.android.settingslib.datastore.ApiContext
import com.android.settings.bluetooth.Utils as BluetoothUtils
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType

/**
 * A data type that dynamically provides a list of available presets for hearing devices.
 *
 * This implementation aggregates every unique preset name available across all currently connected
 * hearing devices.
 */
object HearingDevicePreset : DirectFiniteOptionsType<String> {
    override val externalType: EType<String> = EType.String

    override fun getKey() = "HearingDevicePreset"

    override fun getDescription(context: Context): String =
        context.getString(R.string.hearing_device_preset_description)

    override suspend fun getOptions(
        context: Context,
        apiContext: ApiContext
    ): List<Pair<SafetyAnnotated<String>, SafetyAnnotated<String>>> {
        val bluetoothManager = BluetoothUtils.getLocalBtManager(context) ?: return emptyList()
        val hapProfile = bluetoothManager.profileManager?.hapClientProfile ?: return emptyList()
        val allPresets = mutableSetOf<String>()
        for (device in hapProfile.connectedDevices) {
            val infos = hapProfile.getAllPresetInfo(device)
            infos.forEach { info -> allPresets.add(info.name.lowercase()) }
        }
        return allPresets.map { lowerName ->
            val label = lowerName.replaceFirstChar { it.uppercase() }
            lowerName.safe() to label.safe()
        }
    }
}
