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

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.annotation.LayoutRes
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import com.google.android.setupdesign.GlifRecyclerLayout
import com.google.android.setupdesign.items.AbstractItemHierarchy
import com.google.android.setupdesign.items.IItem
import com.google.android.setupdesign.items.RecyclerItemAdapter

/** Base fragment for Accessibility Setup Wizard screens that utilize a [GlifRecyclerLayout]. */
abstract class BaseSetupWizardFragment : Fragment(), RecyclerItemAdapter.OnItemSelectedListener {
    @get:LayoutRes abstract val fragmentLayoutResId: Int

    @get:IdRes abstract val glifLayoutId: Int

    abstract fun createControllers(adapter: RecyclerItemAdapter): Map<Int, BaseItemController<*>>

    private var controllers: Map<Int, BaseItemController<*>> = emptyMap()

    private var focusDelegate: SudRecyclerViewFocusDelegate? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? = inflater.inflate(fragmentLayoutResId, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val layout = view.findViewById<GlifRecyclerLayout>(glifLayoutId)
        ViewCompat.setAccessibilityPaneTitle(view, layout.headerText)
        val adapter = layout.adapter as RecyclerItemAdapter
        adapter.setOnItemSelectedListener(this)

        controllers = createControllers(adapter)
        controllers.values.forEach { it.initialize() }
        if (savedInstanceState != null) {
            controllers.forEach { (id, controller) ->
                val controllerState = savedInstanceState.getBundle(getControllerKey(id))
                if (controllerState != null) {
                    controller.onRestoreInstanceState(controllerState)
                }
            }
        }

        val recyclerView = layout.recyclerView
        // Disable RecyclerView item animations to prevent unwanted visual flicker or jank
        recyclerView.setItemAnimator(null)
        focusDelegate = SudRecyclerViewFocusDelegate(recyclerView)
        focusDelegate?.onRestoreInstanceState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        focusDelegate?.onSaveInstanceState(outState)
        controllers.forEach { (id, controller) ->
            val controllerState = Bundle()
            controller.onSaveInstanceState(controllerState)
            if (!controllerState.isEmpty) {
                outState.putBundle(getControllerKey(id), controllerState)
            }
        }
    }

    override fun onItemSelected(item: IItem) {
        val itemId = (item as? AbstractItemHierarchy)?.getId() ?: return
        controllers[itemId]?.onItemSelected(requireActivity())
    }

    override fun onStart() {
        super.onStart()
        controllers.values.forEach { it.onStart() }
    }

    override fun onStop() {
        super.onStop()
        controllers.values.forEach { it.onStop() }
    }

    @Suppress("UNCHECKED_CAST")
    protected fun <T : IItem> findItem(adapter: RecyclerItemAdapter, @IdRes id: Int): T? =
        adapter.findItemById(id)?.let { (it as? T) ?: (it.getItemAt(0) as? T) }

    /**
     * Generates a unique state key for a controller based on its ID.
     *
     * Using a prefixed string instead of the raw integer ID prevents potential key collisions with
     * other internal fragment state or system-level Bundle keys.
     */
    private fun getControllerKey(id: Int): String = "$KEY_CONTROLLER_PREFIX$id"

    companion object {
        /**
         * Prefix used for controller state keys in the saved instance state [Bundle]. This provides
         * a namespace for controller data, making the bundle easier to debug and safer from key
         * collisions.
         */
        private const val KEY_CONTROLLER_PREFIX = "controller_state_"
    }
}
