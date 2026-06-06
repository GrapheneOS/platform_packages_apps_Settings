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

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import androidx.fragment.app.FragmentActivity
import com.android.settings.accessibility.setupwizard.items.RestrictedItem
import com.android.settings.display.BrightnessLevelPreference
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.systemui.shared.Flags.brightnessSystemUiDialog

/** Controller for managing the brightness level item in the Setup Wizard. */
class BrightnessLevelItemController(
    private val context: Context,
    item: RestrictedItem,
    private val metadata: BrightnessLevelPreference = BrightnessLevelPreference(),
    private val brightnessLevelDataStore: KeyValueStore = metadata.storage(context),
) : RestrictedItemController<RestrictedItem>(item) {

    private val key = metadata.key
    private var brightnessObserver: KeyedObserver<String>? = null

    override fun bindData(item: RestrictedItem) {
        item.summary = metadata.getSummary(context)
    }

    override fun onStart() {
        super.onStart()
        val observer = KeyedObserver<String> { _, _ -> bindData(targetItem) }
        brightnessObserver = observer

        brightnessLevelDataStore.addObserver(key, observer, context.mainExecutor)

        // Hide this option if restricted. Following the guidance in b/384620216.
        targetItem.isVisible = !targetItem.isRestricted
    }

    override fun onStop() {
        brightnessObserver?.let {
            brightnessLevelDataStore.removeObserver(key, it)
            brightnessObserver = null
        }
    }

    override fun onAction(activity: FragmentActivity) {
        logItemClick(activity)
        metadata.intent(context)?.let { intent ->
            val options =
                ActivityOptions.makeCustomAnimation(
                    context,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out,
                )
            if (brightnessSystemUiDialog()) {
                intent.addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                context.sendBroadcastAsUser(intent, UserHandle.SYSTEM)
            } else {
                options.setOverrideTaskTransition(true)
                context.startActivityAsUser(intent, options.toBundle(), UserHandle.SYSTEM)
            }
        }
    }
}
