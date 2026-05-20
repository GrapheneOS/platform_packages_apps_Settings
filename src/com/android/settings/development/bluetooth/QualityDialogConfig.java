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

package com.android.settings.development.bluetooth;

import android.bluetooth.BluetoothCodecType;

import androidx.annotation.Nullable;

// Keep dialog option counts and defaults in one place so the UI and controller
// stay in sync.
final class QualityDialogConfig {
    static final int LDAC_DEFAULT_INDEX = 3;
    static final int LHDCV5_DEFAULT_INDEX = 9;
    static final int LDAC_OPTION_COUNT = 4;
    static final int LHDCV5_OPTION_COUNT = 10;
    static final int LHDCV5_LOW0_INDEX = 0;

    private QualityDialogConfig() {}

    static boolean isSupportedCodecType(@Nullable BluetoothCodecType codecType) {
        if (codecType == null) {
            return false;
        }
        long codecId = codecType.getCodecId();
        return codecId == BluetoothCodecType.CODEC_ID_SONY_LDAC
                || codecId == BluetoothCodecType.CODEC_ID_LHDCV5;
    }

    static boolean isLdacCodecType(@Nullable BluetoothCodecType codecType) {
        return codecType != null && codecType.getCodecId() == BluetoothCodecType.CODEC_ID_SONY_LDAC;
    }

    static boolean isLhdcv5CodecType(@Nullable BluetoothCodecType codecType) {
        return codecType != null && codecType.getCodecId() == BluetoothCodecType.CODEC_ID_LHDCV5;
    }

    static int getDefaultIndexForCodecType(@Nullable BluetoothCodecType codecType) {
        if (isLhdcv5CodecType(codecType)) {
            return LHDCV5_DEFAULT_INDEX;
        }
        if (isLdacCodecType(codecType)) {
            return LDAC_DEFAULT_INDEX;
        }
        return 0;
    }

    static int getOptionCountForCodecType(@Nullable BluetoothCodecType codecType) {
        if (isLhdcv5CodecType(codecType)) {
            return LHDCV5_OPTION_COUNT;
        }
        if (isLdacCodecType(codecType)) {
            return LDAC_OPTION_COUNT;
        }
        return 0;
    }

    static boolean isSelectableIndexForCodecType(
            int index, @Nullable BluetoothCodecType codecType) {
        if (codecType == null) {
            return false;
        }
        if (index < 0 || index >= getOptionCountForCodecType(codecType)) {
            return false;
        }
        // Keep LOW0 visible in the LHDCV5 dialog but always disabled, even if the
        // peer bitrate window allows it, as index 0 is experimental.
        if (isLhdcv5CodecType(codecType) && index == LHDCV5_LOW0_INDEX) {
            return false;
        }
        return true;
    }

    static String codecTypeToString(@Nullable BluetoothCodecType codecType) {
        if (codecType == null) {
            return "null";
        }
        if (isLhdcv5CodecType(codecType)) {
            return "LHDCV5";
        }
        if (isLdacCodecType(codecType)) {
            return "LDAC";
        }
        return codecType.getCodecName()
                + "(codecId=0x"
                + Long.toHexString(codecType.getCodecId())
                + ")";
    }
}
