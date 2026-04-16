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

import android.content.ComponentName
import android.content.Context
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.FragmentActivity
import com.android.settings.R
import com.android.settings.accessibility.setupwizard.data.ServiceData
import com.google.android.setupdesign.items.Item
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * A controller that manages a Setup Wizard item representing a specific Accessibility Service.
 *
 * This controller dynamically updates the [IItem]'s title and icon by observing a [StateFlow] of
 * [ServiceData]. It handles the visibility of the item and defines the behavior when the item is
 * selected.
 */
class AccessibilityServiceItemController(
    private val context: Context,
    targetItem: Item,
    private val serviceComponentString: String,
    private val serviceDataFlow: StateFlow<ServiceData?>,
) : BaseItemController<Item>(targetItem) {

    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun bindData(item: Item) {
        job?.cancel()
        job =
            coroutineScope.launch {
                serviceDataFlow.filterNotNull().collect { data -> applyData(item, data) }
            }
    }

    override fun onStop() {
        super.onStop()
        job?.cancel()
        job = null
    }

    override fun onItemSelected(activity: FragmentActivity) {
        AccessibilityServiceSetupWizardFragment.show(
            fragmentManager = activity.supportFragmentManager,
            containerId = R.id.fragment_container,
            componentName = ComponentName.unflattenFromString(serviceComponentString)!!,
            description = targetItem.summary.toString(),
        )
    }

    private fun applyData(item: Item, data: ServiceData) {
        item.isVisible = data.isVisible
        if (data.isVisible) {
            item.title = data.title
            item.icon = data.iconBitmap?.toDrawable(context.resources)
        }
    }
}
