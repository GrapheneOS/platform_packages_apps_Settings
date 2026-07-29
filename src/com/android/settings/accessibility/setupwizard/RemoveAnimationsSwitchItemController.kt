/*
 * Copyright (C) 2026 The Android Open Source Project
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

import android.app.settings.SettingsEnums
import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.colorandmotion.ui.RemoveAnimationsPreference
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.google.android.setupdesign.items.SwitchItem

/** Controller for the Remove Animations switch item in the Accessibility Setup Wizard. */
class RemoveAnimationsSwitchItemController(
    private val context: Context,
    item: SwitchItem,
    private val metadata: RemoveAnimationsPreference = RemoveAnimationsPreference(),
    private val removeAnimationsDataStore: KeyValueStore = metadata.storage(context),
) : BaseItemController<SwitchItem>(item) {

    override val metricsCategory: Int = SettingsEnums.SUW_ACCESSIBILITY_TOGGLE_SCREEN_REMOVE_ANIMATIONS

    private val key = metadata.key
    private var removeAnimationsObserver: KeyedObserver<String>? = null

    override fun bindData(item: SwitchItem) {
        item.isVisible = isAvailable()
        item.isChecked = removeAnimationsDataStore.getBoolean(key) ?: false
        item.setOnCheckedChangeListener { _, isChecked -> updateDataStore(isChecked) }
    }

    override fun onStart() {
        super.onStart()
        if (!isAvailable()) return
        val observer =
            KeyedObserver<String> { _, _ ->
                val shouldBeChecked = removeAnimationsDataStore.getBoolean(key) ?: false
                if (targetItem.isChecked != shouldBeChecked) {
                    targetItem.isChecked = shouldBeChecked
                }
            }
        removeAnimationsObserver = observer
        removeAnimationsDataStore.addObserver(key, observer, context.mainExecutor)
    }

    override fun onStop() {
        removeAnimationsObserver?.let {
            removeAnimationsDataStore.removeObserver(key, it)
            removeAnimationsObserver = null
        }
    }

    override fun onItemSelected(activity: FragmentActivity) {
        updateDataStore(!targetItem.isChecked)
    }

    private fun isAvailable(): Boolean =
        Flags.allowRemoveAnimationsInSetupWizard() &&
            context.resources.getBoolean(R.bool.config_allow_remove_animations_in_setup_wizard)

    private fun updateDataStore(value: Boolean) {
        if (removeAnimationsDataStore.getBoolean(key) == value) {
            return
        }
        logItemValueChanged(key = key, value = if (value) 1 else 0)
        removeAnimationsDataStore.setBoolean(key, value)
    }
}
