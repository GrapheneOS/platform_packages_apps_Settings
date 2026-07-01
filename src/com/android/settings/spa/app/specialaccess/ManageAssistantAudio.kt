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

package com.android.settings.spa.app.specialaccess

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import androidx.compose.runtime.Composable
import com.android.settings.R
import com.android.settingslib.spaprivileged.model.app.AppOps
import com.android.settingslib.spaprivileged.template.app.AppOpPermissionListModel
import com.android.settingslib.spaprivileged.template.app.AppOpPermissionRecord
import com.android.settingslib.spaprivileged.template.app.TogglePermissionAppListProvider

object ManageAssistantAudioAppListProvider : TogglePermissionAppListProvider {
    override val permissionType = "ManageAssistantAudio"

    override fun createModel(context: Context) = ManageAssistantAudioListModel(context)
}

class ManageAssistantAudioListModel(context: Context) : AppOpPermissionListModel(context) {
    override val pageTitleResId = R.string.manage_assistant_audio_title
    override val switchTitleResId = R.string.allow_manage_assistant_audio
    override val footerResId = R.string.allow_manage_assistant_audio_description
    override val appOps = AppOps(op = AppOpsManager.OP_MANAGE_ASSISTANT_AUDIO, setModeByUid = true)
    override val permission = Manifest.permission.MANAGE_ASSISTANT_AUDIO

    @Composable
    override fun isAllowed(record: AppOpPermissionRecord): () -> Boolean? {
        // Enforce aconfig flag check locally in SPA
        if (!android.media.audio.Flags.manageAssistantAudioPermissionSpecial()) {
            return { false }
        }
        return super.isAllowed(record)
    }

    override fun setAllowed(record: AppOpPermissionRecord, newAllowed: Boolean) {
        if (!android.media.audio.Flags.manageAssistantAudioPermissionSpecial()) return
        super.setAllowed(record, newAllowed)
    }
}

fun <T> T.runIfManageAssistantAudioEnabled(block: T.() -> T): T {
    if (android.media.audio.Flags.manageAssistantAudioPermissionSpecial()) {
        return block()
    }
    return this
}
