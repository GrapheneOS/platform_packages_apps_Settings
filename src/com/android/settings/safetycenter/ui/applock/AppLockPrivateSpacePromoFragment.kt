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

package com.android.settings.safetycenter.ui.applock

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_COLLAPSE
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_DISMISS
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_EXPAND
import com.android.settings.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/** Fragment that shows App Lock Private Space promo card. */
class AppLockPrivateSpacePromoFragment : BottomSheetDialogFragment() {

    override fun getTheme(): Int = R.style.AppLockPrivateSpacePromoCardDialogStyle

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        inflater.inflate(
            R.layout.app_lock_private_space_promo_card,
            container,
            /* attachToRoot = */ false,
        )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<TextView>(R.id.settings_text_button).setOnClickListener {
            launchPrivateSpaceSettings()
        }

        view.findViewById<Button>(R.id.dismiss_button).setOnClickListener { dismiss() }
    }

    override fun onStart() {
        super.onStart()
        val dialog = dialog as? BottomSheetDialog

        // Apply bottom sheet dialog background to navigation bar (edge-to-edge)
        dialog?.window?.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)

        // Clip content to bottom sheet rounded corners to prevent overflow under large display
        // sizes
        val bottomSheet =
            dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        bottomSheet?.clipToOutline = true

        if (bottomSheet != null) {
            val behavior = BottomSheetBehavior.from(bottomSheet)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
            behavior.isFitToContents = true

            // Set height to 3/4th the screen size so that users can cancel by clicking outside
            val windowMetrics =
                requireContext().getSystemService(WindowManager::class.java).currentWindowMetrics
            val screenHeight = windowMetrics.bounds.height()
            val desiredHeight = (screenHeight * RATIO_DESIRED_HEIGHT_TO_SCREEN_HEIGHT).toInt()

            behavior.peekHeight = desiredHeight
            behavior.maxHeight = desiredHeight

            // BottomSheetBehavior automatically attaches custom accessibility actions (such as
            // ACTION_DISMISS) to the bottom sheet container. Voice Access treats any node with
            // custom accessibility actions as an interactive target and overlays a redundant voice
            // badge on the container. We suppress those actions and mark the container as not
            // important for accessibility.
            bottomSheet.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            bottomSheet.isFocusable = false
            bottomSheet.isClickable = false
            ViewCompat.setAccessibilityDelegate(
                bottomSheet,
                object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: AccessibilityNodeInfoCompat,
                    ) {
                        // We must remove all possible accessibility actions from the View's tags
                        // here rather than from the AccessibilityNodeInfoCompat because
                        // BottomSheetBehavior injects its actions via ViewCompat tags, which are
                        // appended to the node info after this method returns.
                        ViewCompat.removeAccessibilityAction(host, ACTION_DISMISS.id)
                        ViewCompat.removeAccessibilityAction(host, ACTION_EXPAND.id)
                        ViewCompat.removeAccessibilityAction(host, ACTION_COLLAPSE.id)
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isFocusable = false
                        info.isClickable = false
                    }
                },
            )
        }
    }

    private fun launchPrivateSpaceSettings() {
        try {
            startActivity(getPrivateSpaceSettingsIntent(requireContext()))
            dismiss()
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Failed to launch Private Space settings, dismissing and showing toast", e)
            dismiss()
            Toast.makeText(requireContext(), R.string.disabled_feature, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "AppLockPSPromoFrag"
        private const val RATIO_DESIRED_HEIGHT_TO_SCREEN_HEIGHT = 0.75
        internal const val DIALOG_TAG = "AppLockPrivateSpacePromoDialog"
        internal const val ACTION_OPEN_PRIVATE_SPACE_SETTINGS =
            "com.android.settings.action.OPEN_PRIVATE_SPACE_SETTINGS"

        /** Returns a package-scoped implicit intent to open Private Space settings. */
        internal fun getPrivateSpaceSettingsIntent(context: Context): Intent {
            return Intent(ACTION_OPEN_PRIVATE_SPACE_SETTINGS).apply {
                setPackage(context.packageName)
            }
        }

        /**
         * Checks if Private Space is supported on the device by verifying if the system can resolve
         * the [ACTION_OPEN_PRIVATE_SPACE_SETTINGS] intent within the settings package.
         *
         * @param context the context used to retrieve the package name and package manager.
         * @return `true` if the Private Space settings activity exists and is enabled, `false`
         *   otherwise.
         */
        internal fun isSupported(context: Context): Boolean {
            return getPrivateSpaceSettingsIntent(context).resolveActivity(context.packageManager) !=
                null
        }
    }
}
