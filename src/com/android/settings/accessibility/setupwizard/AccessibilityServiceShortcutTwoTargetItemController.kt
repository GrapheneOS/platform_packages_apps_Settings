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
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LifecycleOwner
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityDialogUtils.DialogEnums.ENABLE_WARNING_FROM_SHORTCUT
import com.android.settings.accessibility.AccessibilityDialogUtils.DialogEnums.ENABLE_WARNING_FROM_SHORTCUT_TOGGLE
import com.android.settings.accessibility.a11yservice.ui.A11yServiceShortcutPreference
import com.android.settings.accessibility.a11yservice.ui.A11yServiceShortcutPreference.Companion.SERVICE_WARNING_DIALOG_REQUEST_CODE
import com.android.settings.accessibility.extensions.isInSetupWizard
import com.android.settings.accessibility.extensions.isServiceWarningRequired
import com.android.settings.accessibility.setupwizard.items.TwoTargetItem
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.datastore.KeyValueStore

/**
 * Controller for the accessibility service shortcut two target item in the Accessibility Setup
 * Wizard.
 */
class AccessibilityServiceShortcutTwoTargetItemController(
    context: Context,
    private val serviceInfo: AccessibilityServiceInfo,
    item: TwoTargetItem,
    private val metadata: A11yServiceShortcutPreference,
    private val dataStore: KeyValueStore,
    private val fragmentManager: FragmentManager,
    private val lifecycleOwner: LifecycleOwner,
) : BaseShortcutTwoTargetItemController(context, item, metadata, dataStore, fragmentManager) {

    override val key = metadata.key

    override fun initialize() {
        fragmentManager.setFragmentResultListener(
            SERVICE_WARNING_DIALOG_REQUEST_CODE,
            lifecycleOwner,
        ) { requestKey, result ->
            if (requestKey == SERVICE_WARNING_DIALOG_REQUEST_CODE) {
                val allow: Boolean =
                    AccessibilityServiceWarningDialogFragment.getResultStatus(result) ==
                        AccessibilityServiceWarningDialogFragment.RESULT_STATUS_ALLOW
                val source =
                    AccessibilityServiceWarningDialogFragment.getResultDialogContext(result)
                handleWarningDialogResult(allow, source)
            }
        }

        targetItem.onBindViewListener = { view: View ->
            view.findViewById<View>(R.id.sud_items_switch)?.apply {
                accessibilityDelegate =
                    object : View.AccessibilityDelegate() {
                        // Intercepts accessibility clicks (like TalkBack double-tap) to handle
                        // the toggle via onToggleClicked. This prevents the default Switch
                        // announcement from overlapping with the widget's focus announcement,
                        // ensuring a single, clear state update
                        override fun performAccessibilityAction(
                            host: View,
                            action: Int,
                            args: Bundle?,
                        ): Boolean {
                            if (action == AccessibilityNodeInfo.ACTION_CLICK) {
                                onToggleClicked(!targetItem.isChecked)
                                return true
                            }
                            return super.performAccessibilityAction(host, action, args)
                        }
                    }
            }
        }
    }

    override fun onSettingsClicked(activity: FragmentActivity) {
        if (serviceInfo.isServiceWarningRequired(context)) {
            showWarningDialog(ENABLE_WARNING_FROM_SHORTCUT)
        } else {
            super.onSettingsClicked(activity)
        }
    }

    override fun onToggleClicked(isChecked: Boolean) {
        if (dataStore.getBoolean(key) == isChecked) {
            return
        }

        if (isChecked && serviceInfo.isServiceWarningRequired(context)) {
            showWarningDialog(ENABLE_WARNING_FROM_SHORTCUT_TOGGLE)
        } else {
            writeToDataStore(isChecked)
            if (isChecked) {
                showTutorial()
            }
        }
    }

    private fun handleWarningDialogResult(allow: Boolean, source: Int) {
        if (!allow) {
            if (source == ENABLE_WARNING_FROM_SHORTCUT_TOGGLE) {
                // Revert the switch UI to its original state since the user cancelled the
                // warning dialog and the data store hasn't been updated.
                bindData(targetItem)
            }
            return
        }

        when (source) {
            ENABLE_WARNING_FROM_SHORTCUT_TOGGLE -> {
                writeToDataStore(true)
                showTutorial()
            }
            ENABLE_WARNING_FROM_SHORTCUT -> {
                (context as? FragmentActivity)?.let { navigateToEditShortcutSettings(it) }
            }
        }
    }

    private fun showWarningDialog(source: Int) {
        AccessibilityServiceWarningDialogFragment.showDialog(
            fragmentManager = fragmentManager,
            componentName = serviceInfo.componentName,
            source = source,
            requestKey = SERVICE_WARNING_DIALOG_REQUEST_CODE,
        )
    }

    companion object {
        fun create(
            context: Context,
            item: TwoTargetItem,
            serviceInfo: AccessibilityServiceInfo,
            fragmentManager: FragmentManager,
            lifecycleOwner: LifecycleOwner,
        ): AccessibilityServiceShortcutTwoTargetItemController {
            val metricsCategory =
                featureFactory.accessibilityPageIdFeatureProvider.getCategory(
                    serviceInfo.componentName
                )
            val metadata =
                A11yServiceShortcutPreference(
                    context,
                    serviceInfo,
                    metricsCategory,
                    context.isInSetupWizard(),
                )

            return AccessibilityServiceShortcutTwoTargetItemController(
                context,
                serviceInfo,
                item,
                metadata,
                metadata.storage(context),
                fragmentManager,
                lifecycleOwner,
            )
        }
    }
}
