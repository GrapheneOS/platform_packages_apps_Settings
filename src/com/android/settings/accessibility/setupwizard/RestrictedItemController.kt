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

package com.android.settings.accessibility.setupwizard

import androidx.fragment.app.FragmentActivity
import com.android.settings.accessibility.setupwizard.items.restricted.RestrictedComponent
import com.google.android.setupdesign.items.IItem

/**
 * A base [BaseItemController] that intercepts the [onItemSelected] action when the item is
 * restricted.
 */
abstract class RestrictedItemController<T>(targetItem: T) : BaseItemController<T>(targetItem)
    where T : IItem, T : RestrictedComponent {

    final override fun onItemSelected(activity: FragmentActivity) {
        if (targetItem.isRestricted) {
            // Do nothing if restricted.
            // In Setup Wizard, restricted items are non-interactive to maintain a streamlined flow.
            return
        }
        onAction(activity)
    }

    /**
     * The action to perform when the item is selected and NOT restricted.
     *
     * @param activity The activity currently handling the selection callback.
     */
    abstract fun onAction(activity: FragmentActivity)
}
