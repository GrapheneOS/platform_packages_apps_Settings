/*
 * Copyright (C) 2025 The Android Open Source Project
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

import android.app.settings.SettingsEnums
import android.os.Bundle
import android.view.View
import androidx.fragment.app.FragmentActivity
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.google.android.setupdesign.items.AbstractItemHierarchy
import com.google.android.setupdesign.items.IItem

/**
 * Abstract base controller for managing the state and behavior of a specific [IItem] within a Setup
 * Wizard list.
 *
 * @param T The specific type of [IItem] this controller manages.
 * @property targetItem The specific item instance managed by this controller.
 */
abstract class BaseItemController<T : IItem>(val targetItem: T) {

    /** The metrics category for this controller. Defaults to [SettingsEnums.SUW_ACCESSIBILITY]. */
    open val metricsCategory: Int = SettingsEnums.SUW_ACCESSIBILITY

    /**
     * Prepares the controller's structural state.
     *
     * This is called once when the view hierarchy is created (e.g., in onViewCreated). Unlike
     * [onStart], this should be used for one-time setup that does not depend on dynamic state that
     * might change while the fragment is stopped.
     */
    open fun initialize() {}

    /**
     * Binds data to the managed [targetItem].
     *
     * Implementations must ensure this method is safe to call multiple times during the lifecycle.
     *
     * @param item The item instance to bind data to.
     */
    abstract fun bindData(item: T)

    /**
     * Called when the controller becomes visible. Synchronizes the UI state.
     *
     * This method triggers [bindData] to ensure the item reflects the latest information, including
     * changes that occurred while the screen was in the background. It should also be used to
     * register observers or listeners.
     */
    open fun onStart() {
        bindData(targetItem)
    }

    /**
     * Called when the controller is no longer active or visible.
     *
     * Use this to unregister listeners or perform cleanup to prevent memory leaks.
     */
    open fun onStop() {}

    /**
     * Called to retrieve per-instance state from a controller before being killed so that the state
     * can be restored in [onRestoreInstanceState].
     *
     * @param outState Bundle in which to place your saved state.
     */
    open fun onSaveInstanceState(outState: Bundle) {}

    /**
     * This method is called after [initialize] when the fragment is being re-initialized from a
     * previously saved state, given here in [savedInstanceState].
     *
     * @param savedInstanceState the data most recently supplied in [onSaveInstanceState].
     */
    open fun onRestoreInstanceState(savedInstanceState: Bundle) {}

    /**
     * Action to perform when the managed item is selected or clicked.
     *
     * @param activity The activity currently handling the selection callback.
     */
    abstract fun onItemSelected(activity: FragmentActivity)

    /**
     * Logs an event when a user directly modifies a setting or changes a state variable associated
     * with a specific item (e.g., toggling a switch, choosing a list preference).
     *
     * @param key A non-null, non-empty string key uniquely identifying the changed preference item.
     * @param value The new integer configuration or state value.
     */
    protected fun logItemValueChanged(key: String?, value: Int) {
        if (key.isNullOrEmpty()) return
        featureFactory.metricsFeatureProvider.changed(metricsCategory, key, value)
    }

    /**
     * Logs a click event targeting a managed [targetItem].
     *
     * Extracts the layout's XML resource entry name to use as the metrics tracking key. Safely
     * cancels execution if the item's underlying ID is invalid or unresolvable.
     *
     * @param activity The activity context used to look up resource names.
     */
    protected fun logItemClick(activity: FragmentActivity) {
        val itemId = getIdFromItem()
        val key = getResourceIdName(activity, itemId)

        if (key.isNullOrEmpty()) return
        featureFactory.metricsFeatureProvider.clicked(metricsCategory, key)
    }

    /** Returns the ID of the managed [targetItem], or [View.NO_ID] if not available. */
    private fun getIdFromItem(): Int = (targetItem as? AbstractItemHierarchy)?.getId() ?: View.NO_ID

    /**
     * Retrieves the entry name of a resource ID.
     *
     * @param activity The activity context to access resources.
     * @param id The resource ID.
     * @return The resource entry name, or null if the ID is [View.NO_ID] or not found.
     */
    private fun getResourceIdName(activity: FragmentActivity, id: Int): String? {
        if (id == View.NO_ID) return null
        return try {
            activity.resources.getResourceEntryName(id)
        } catch (e: Exception) {
            null
        }
    }
}
