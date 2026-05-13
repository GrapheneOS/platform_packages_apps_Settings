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
import com.android.settings.accessibility.setupwizard.items.RestrictedItem
import com.android.settings.accessibility.setupwizard.items.restricted.AccessibilityServicePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** A controller that manages a Setup Wizard item representing a specific Accessibility Service. */
abstract class AccessibilityServiceItemController(
    private val context: Context,
    targetItem: RestrictedItem,
    private val serviceComponentString: String,
    private val serviceDataFlow: StateFlow<ServiceData?>,
) : RestrictedItemController<RestrictedItem>(targetItem) {

    private val componentName: ComponentName? =
        ComponentName.unflattenFromString(serviceComponentString)
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun bindData(item: RestrictedItem) {
        job?.cancel()
        job =
            coroutineScope.launch {
                serviceDataFlow.filterNotNull().collect { data -> applyData(item, data) }
            }
    }

    override fun onStart() {
        componentName?.let {
            targetItem.restrictionPolicy = AccessibilityServicePolicy(it.packageName)
            targetItem.syncState(context)
        }
        super.onStart()
    }

    override fun onStop() {
        super.onStop()
        job?.cancel()
        job = null
    }

    override fun onAction(activity: FragmentActivity) {
        logItemClick(activity)
        componentName?.let {
            AccessibilityServiceSetupWizardFragment.show(
                fragmentManager = activity.supportFragmentManager,
                containerId = R.id.fragment_container,
                componentName = it,
                description = targetItem.summary.toString(),
                metricsCategory = metricsCategory,
            )
        }
    }

    private fun applyData(item: RestrictedItem, data: ServiceData) {
        item.isVisible = data.isVisible
        if (data.isVisible) {
            item.title = data.title
            item.icon = data.iconBitmap?.toDrawable(context.resources)
            item.syncState(context)
        }
    }
}
