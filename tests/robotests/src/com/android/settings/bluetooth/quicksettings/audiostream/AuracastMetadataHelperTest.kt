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

import android.bluetooth.BluetoothLeAudioContentMetadata
import android.bluetooth.BluetoothLeBroadcastMetadata
import android.bluetooth.BluetoothLeBroadcastSubgroup
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuracastMetadataHelperTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var metadata: BluetoothLeBroadcastMetadata

    @Mock private lateinit var subgroup: BluetoothLeBroadcastSubgroup

    @Mock private lateinit var contentMetadata: BluetoothLeAudioContentMetadata

    @Test
    fun getAudioContextType_emptySubgroups_defaultsToMedia() {
        whenever(metadata.subgroups).thenReturn(emptyList())

        val result = AuracastMetadataHelper.getAudioContextType(metadata)

        assertThat(result).isEqualTo(AudioContextType.MEDIA_BROADCAST)
    }

    @Test
    fun getAudioContextType_nullContentMetadata_defaultsToMedia() {
        whenever(subgroup.contentMetadata).thenReturn(null)
        whenever(metadata.subgroups).thenReturn(listOf(subgroup))

        val result = AuracastMetadataHelper.getAudioContextType(metadata)

        assertThat(result).isEqualTo(AudioContextType.MEDIA_BROADCAST)
    }

    @Test
    fun getAudioContextType_emptyRawMetadata_defaultsToMedia() {
        whenever(contentMetadata.rawMetadata).thenReturn(byteArrayOf())
        whenever(subgroup.contentMetadata).thenReturn(contentMetadata)
        whenever(metadata.subgroups).thenReturn(listOf(subgroup))

        val result = AuracastMetadataHelper.getAudioContextType(metadata)

        assertThat(result).isEqualTo(AudioContextType.MEDIA_BROADCAST)
    }

    @Test
    fun getAudioContextType_mediaBroadcastBytes_returnsMedia() {
        // [Length = 3, Type = 0x02, Low Byte = 0x04, High Byte = 0x00]
        val rawBytes = byteArrayOf(3, 0x02, 0x04, 0x00)
        whenever(contentMetadata.rawMetadata).thenReturn(rawBytes)
        whenever(subgroup.contentMetadata).thenReturn(contentMetadata)
        whenever(metadata.subgroups).thenReturn(listOf(subgroup))

        val result = AuracastMetadataHelper.getAudioContextType(metadata)

        assertThat(result).isEqualTo(AudioContextType.MEDIA_BROADCAST)
    }

    @Test
    fun getAudioContextType_announcementBytes_returnsAnnouncement() {
        // [Length = 3, Type = 0x02, Low Byte = 0x10, High Byte = 0x00]
        val rawBytes = byteArrayOf(3, 0x02, 0x10, 0x00)
        whenever(contentMetadata.rawMetadata).thenReturn(rawBytes)
        whenever(subgroup.contentMetadata).thenReturn(contentMetadata)
        whenever(metadata.subgroups).thenReturn(listOf(subgroup))

        val result = AuracastMetadataHelper.getAudioContextType(metadata)

        assertThat(result).isEqualTo(AudioContextType.ANNOUNCEMENT)
    }

    @Test
    fun getAudioContextType_multiElementLtv_returnsCorrectType() {
        // First element: dummy tag [Length = 2, Type = 0x01, Val = 0xff] (takes offset from 0 to 3)
        // Second element: target tag [Length = 3, Type = 0x02, Low Byte = 0x10, High Byte = 0x00]
        val rawBytes =
            byteArrayOf(
                2,
                0x01,
                0xff.toByte(), // First LTV element
                3,
                0x02,
                0x10,
                0x00, // Second LTV element (Announcement context)
            )
        whenever(contentMetadata.rawMetadata).thenReturn(rawBytes)
        whenever(subgroup.contentMetadata).thenReturn(contentMetadata)
        whenever(metadata.subgroups).thenReturn(listOf(subgroup))

        val result = AuracastMetadataHelper.getAudioContextType(metadata)

        assertThat(result).isEqualTo(AudioContextType.ANNOUNCEMENT)
    }
}
