/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.accessibility.setupwizard

import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.android.settings.accessibility.setupwizard.items.RestrictedSwitchItem
import com.android.settings.display.AutoBrightnessScreen
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver

/** Controller for the Auto-Brightness switch item in the Accessibility Setup Wizard. */
class AutoBrightnessSwitchItemController(
    private val context: Context,
    item: RestrictedSwitchItem,
    private val metadata: AutoBrightnessScreen = AutoBrightnessScreen(),
    private val autoBrightnessDataStore: KeyValueStore = metadata.storage(context),
) : RestrictedItemController<RestrictedSwitchItem>(item) {

    private val key = metadata.key
    private var autoBrightnessObserver: KeyedObserver<String>? = null

    override fun bindData(item: RestrictedSwitchItem) {
        item.isChecked = autoBrightnessDataStore.getBoolean(key) ?: false
        item.setOnCheckedChangeListener { _, isChecked -> updateDataStore(isChecked) }
    }

    override fun onStart() {
        super.onStart()
        val observer = KeyedObserver<String> { _, _ -> bindData(targetItem) }
        autoBrightnessObserver = observer

        autoBrightnessDataStore.addObserver(key, observer, context.mainExecutor)

        // Hide this option if restricted. Following the guidance in b/384620216.
        targetItem.isVisible = !targetItem.isRestricted
    }

    override fun onStop() {
        autoBrightnessObserver?.let {
            autoBrightnessDataStore.removeObserver(key, it)
            autoBrightnessObserver = null
        }
    }

    override fun onAction(activity: FragmentActivity) {
        updateDataStore(!targetItem.isChecked)
    }

    private fun updateDataStore(value: Boolean) {
        if (autoBrightnessDataStore.getBoolean(key) == value) {
            return
        }
        logItemValueChanged(key = key, value = if (value) 1 else 0)
        autoBrightnessDataStore.setBoolean(key, value)
    }
}
