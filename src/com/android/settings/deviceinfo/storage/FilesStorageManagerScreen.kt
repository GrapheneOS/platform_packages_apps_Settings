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

package com.android.settings.deviceinfo.storage

import android.content.Intent
import android.os.storage.StorageManager
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_STORAGE
import com.android.settingslib.metadata.preferencesapi.category.Category

@ProvidePreferenceScreen(FilesStorageManagerScreen.KEY)
class FilesStorageManagerScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.STORAGE,
        purpose = R.string.files_browse_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_STORAGE)

        intent { Intent(StorageManager.ACTION_MANAGE_STORAGE) }
    }

    companion object {
        const val KEY = "files_storage_manager_screen"
    }
}
