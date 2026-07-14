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

package com.android.settings.bluetooth.quicksettings.audiostream

import android.bluetooth.BluetoothLeBroadcastMetadata

/** Represents the platform-agnostic type of audio context for a broadcast stream. */
enum class AudioContextType {
    /** Represents an announcement audio context. */
    ANNOUNCEMENT,

    /** Represents a media broadcast audio context. */
    MEDIA_BROADCAST,
}

/** Helper object for parsing Bluetooth LE audio metadata. */
object AuracastMetadataHelper {
    // 0x02 indicates Audio Context Type according to Bluetooth Core Spec
    const val AUDIO_CONTEXT_TYPE_DATA_TYPE = 0x02
    const val AUDIO_CONTEXT_TYPE_DATA_LENGTH = 3
    // bit 2 (0x0004): Media Broadcast context.
    const val MEDIA_BROADCAST_CONTEXT_BIT = 0x0004
    // bit 4 (0x0010): Instructional / Announcement context
    const val ANNOUNCEMENT_CONTEXT_BIT = 0x0010

    /**
     * Parses the subgroups of [BluetoothLeBroadcastMetadata] to determine the audio context type.
     *
     * @param source the [BluetoothLeBroadcastMetadata] representing the audio stream.
     * @return the [AudioContextType] determined from the broadcast metadata.
     */
    fun getAudioContextType(source: BluetoothLeBroadcastMetadata): AudioContextType {
        for (subgroup in source.subgroups) {
            val rawMetadata = subgroup.contentMetadata?.rawMetadata ?: continue
            var offset = 0
            while (offset + 2 <= rawMetadata.size) {
                val length = rawMetadata[offset++].toInt() and 0xFF
                if (length == 0 || offset + length > rawMetadata.size) {
                    break
                }
                val type = rawMetadata[offset++].toInt() and 0xFF
                if (
                    type == AUDIO_CONTEXT_TYPE_DATA_TYPE && length == AUDIO_CONTEXT_TYPE_DATA_LENGTH
                ) {
                    val contexts =
                        (rawMetadata[offset].toInt() and 0xFF) or
                            ((rawMetadata[offset + 1].toInt() and 0xFF) shl 8)
                    if ((contexts and ANNOUNCEMENT_CONTEXT_BIT) != 0) {
                        return AudioContextType.ANNOUNCEMENT
                    }
                    if ((contexts and MEDIA_BROADCAST_CONTEXT_BIT) != 0) {
                        return AudioContextType.MEDIA_BROADCAST
                    }
                }
                offset += length - 1
            }
        }
        return AudioContextType.MEDIA_BROADCAST
    }
}
