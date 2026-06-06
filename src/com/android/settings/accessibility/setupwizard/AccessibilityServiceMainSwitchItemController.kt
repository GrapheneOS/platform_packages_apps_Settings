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

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LifecycleOwner
import com.android.settings.accessibility.AccessibilityDialogUtils.DialogEnums.ENABLE_WARNING_FROM_TOGGLE
import com.android.settings.accessibility.AccessibilityServiceUtils
import com.android.settings.accessibility.a11yservice.ui.UseServicePreference
import com.android.settings.accessibility.extensions.isServiceWarningRequired
import com.android.settings.accessibility.setupwizard.items.MainSwitchItem
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment
import com.android.settings.accessibility.shared.dialogs.DisableAccessibilityServiceDialogFragment
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver

class AccessibilityServiceMainSwitchItemController(
    private val context: Context,
    private val serviceInfo: AccessibilityServiceInfo,
    item: MainSwitchItem,
    private val fragmentManager: FragmentManager,
    private val lifecycleOwner: LifecycleOwner,
    override val metricsCategory: Int =
        featureFactory.accessibilityPageIdFeatureProvider.getCategory(serviceInfo.componentName),
    private val useServiceMetadata: UseServicePreference =
        UseServicePreference(context, serviceInfo, metricsCategory),
    private val useServiceMetadataDataStore: KeyValueStore = useServiceMetadata.storage(context),
) : BaseItemController<MainSwitchItem>(item) {

    private val key = useServiceMetadata.key

    private var useServiceObserver: KeyedObserver<String>? = null

    override fun initialize() {
        AccessibilityServiceUtils.writeConfigDefaultAccessibilityServiceShortcutTargetIfNeeded(
            context,
            serviceInfo.componentName,
        )
        fragmentManager.setFragmentResultListener(
            SERVICE_WARNING_DIALOG_REQUEST_CODE,
            lifecycleOwner,
        ) { requestKey, result ->
            if (requestKey == SERVICE_WARNING_DIALOG_REQUEST_CODE) {
                val allow: Boolean =
                    AccessibilityServiceWarningDialogFragment.getResultStatus(result) ==
                        AccessibilityServiceWarningDialogFragment.RESULT_STATUS_ALLOW
                if (allow) {
                    updateDataStore(true)
                }
            }
        }
    }

    override fun bindData(item: MainSwitchItem) {
        with(useServiceMetadata) {
            item.isVisible = isAvailable(context)
            item.title = getTitle(context)
            item.isChecked = useServiceMetadataDataStore.getBoolean(key) ?: false
        }

        item.setOnItemClickInterceptor {
            (context as? FragmentActivity)?.let { activity ->
                toggleService(activity)
                true
            } ?: false
        }
    }

    override fun onStart() {
        super.onStart()
        if (useServiceObserver != null) {
            return
        }

        val observer = KeyedObserver<String> { _, _ -> bindData(targetItem) }
        useServiceObserver = observer

        useServiceMetadataDataStore.addObserver(key, observer, context.mainExecutor)
    }

    override fun onStop() {
        useServiceObserver?.let {
            useServiceMetadataDataStore.removeObserver(key, it)
            useServiceObserver = null
        }
    }

    private fun toggleService(activity: FragmentActivity) {
        val newValue = !targetItem.isChecked
        if (newValue) {
            if (serviceInfo.isServiceWarningRequired(context)) {
                AccessibilityServiceWarningDialogFragment.showDialog(
                    fragmentManager = fragmentManager,
                    componentName = serviceInfo.componentName,
                    source = ENABLE_WARNING_FROM_TOGGLE,
                    requestKey = SERVICE_WARNING_DIALOG_REQUEST_CODE,
                )
            } else {
                updateDataStore(true)
            }
        } else {
            DisableAccessibilityServiceDialogFragment.showDialog(
                fragmentManager = fragmentManager,
                componentName = serviceInfo.componentName,
            )
        }
    }

    private fun updateDataStore(value: Boolean) {
        if (useServiceMetadataDataStore.getBoolean(key) != value) {
            logItemValueChanged(key = key, value = if (value) 1 else 0)
            useServiceMetadataDataStore.setBoolean(key, value)
        }
    }

    companion object {
        private const val SERVICE_WARNING_DIALOG_REQUEST_CODE =
            "serviceWarningRequestFromUseServiceToggle"
    }
}
