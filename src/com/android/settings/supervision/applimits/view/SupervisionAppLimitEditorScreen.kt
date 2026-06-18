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

package com.android.settings.supervision.applimits.view

import android.app.Activity.RESULT_OK
import android.app.Dialog
import android.app.settings.SettingsEnums
import android.app.supervision.PackageUsagePolicy
import android.app.supervision.flags.Flags
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.supervision.SupervisionSessionController
import com.android.settings.supervision.SupervisionSessionController.Companion.SUPERVISION_AUTH_SESSION_KEY
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepositoryImpl
import com.android.settings.supervision.applimits.viewmodel.AppLimitEditorViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceTitleProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import com.android.settingslib.widget.IntroPreference
import com.android.settingslib.widget.UntitledPreferenceCategoryMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@ProvidePreferenceScreen(SupervisionAppLimitEditorScreen.KEY)
open class SupervisionAppLimitEditorScreen :
    PreferenceScreenMixin, PreferenceLifecycleProvider, PreferenceTitleProvider {
    private lateinit var packageName: String
    private lateinit var fragmentViewModel: AppLimitEditorViewModel
    private lateinit var repository: SupervisionAppLimitsRepository
    private lateinit var fragment: CatalystFragment

    override val key: String = KEY

    override val purpose: Int
        get() = R.string.supervision_app_limit_editor_purpose

    override fun getTitle(context: Context): CharSequence {
        return ""
    }

    override val highlightMenuKey: Int
        get() = R.string.menu_key_supervision

    override fun getMetricsCategory() = SettingsEnums.SUPERVISION_APP_LIMIT_EDITOR

    open fun createRepository(context: Context): SupervisionAppLimitsRepository =
        SupervisionAppLimitsRepositoryImpl(context)

    override fun onCreate(context: PreferenceLifecycleContext) {
        if (isContainer(context)) {
            fragment = context.lifecycleOwner as CatalystFragment
            val argPackageName = fragment.arguments?.getString(ARG_PACKAGE_NAME)
            if (argPackageName == null) {
                fragment.activity?.finish()
                return
            }
            packageName = argPackageName
            repository = createRepository(context)

            // Restore the policy from arguments if it exists in case of rotation.
            val restoredPolicy: PackageUsagePolicy? =
                fragment.arguments?.getParcelable(
                    RESTORED_POLICY_KEY,
                    PackageUsagePolicy::class.java,
                )
            val policy: PackageUsagePolicy? =
                restoredPolicy
                    ?: fragment.arguments?.getParcelable(ARG_POLICY, PackageUsagePolicy::class.java)

            val editorViewModelFactory =
                AppLimitEditorViewModel.Factory(packageName, policy, repository)
            fragmentViewModel =
                ViewModelProvider(fragment, editorViewModelFactory)
                    .get(AppLimitEditorViewModel::class.java)

            if (restoredPolicy != null) {
                val resultIntent = Intent().apply { putExtra(UPDATED_POLICY_KEY, restoredPolicy) }
                fragment.activity?.setResult(RESULT_OK, resultIntent)
            }

            context.childFragmentManager.setFragmentResultListener(
                SystemAppWarningDialogFragment.REQUEST_KEY_BLOCK_CONFIRMED,
                context.lifecycleOwner,
            ) { _, _ ->
                val switch =
                    context.findPreference<SwitchPreferenceCompat>(
                        SupervisionAppLimitEditorAllowSwitchPreference.KEY
                    )
                switch?.isChecked = false
                updateBlockedTextPreference(context, isVisible = true)
                updateBlockingPolicy(false)
            }

            context.lifecycleScope.launch {
                fragment.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    fragmentViewModel.appItem.collect { appItem ->
                        if (appItem != null) {
                            updatePreferences(context, appItem)
                        }
                    }
                }
            }
        }
    }

    private fun updatePreferences(context: PreferenceLifecycleContext, appItem: AppItemData) {
        val intro =
            context.findPreference<IntroPreference>(SupervisionAppLimitEditorIntroPreference.KEY)
        intro?.let {
            it.title = appItem.appName
            it.setAppIcon(appItem.icon!!)
        }
        val switch =
            context.findPreference<SwitchPreferenceCompat>(
                SupervisionAppLimitEditorAllowSwitchPreference.KEY
            )
        switch?.let {
            val isAppAllowed =
                appItem.policy?.getType() == PackageUsagePolicy.TYPE_ALLOWED ||
                    appItem.policy == null
            it.isChecked = isAppAllowed
            updateBlockedTextPreference(context, isVisible = !isAppAllowed)
            if (!fragmentViewModel.canBeDisabled) {
                it.isEnabled = false
            }
        }
        switch?.setOnPreferenceChangeListener { _, newValue ->
            val isAllowed = newValue as Boolean
            if (!isAllowed && appItem.isSystemApp) {
                SystemAppWarningDialogFragment.show(context.childFragmentManager)
                false
            } else {
                updateBlockingPolicy(isAllowed)
                updateBlockedTextPreference(context, isVisible = !isAllowed)
                true
            }
        }
        val appDetailsPreference =
            context.findPreference<Preference>(SupervisionAppLimitEditorAppDetailsPreference.KEY)
        appDetailsPreference?.let {
            SupervisionAppLimitEditorAppDetailsPreference.setIntent(it, appItem.packageName)
        }
    }

    private fun updateBlockingPolicy(isAllowed: Boolean) {
        fragmentViewModel.updateBlockingPolicy(!isAllowed)

        // Update the activity result with the updated policy.
        val resultIntent =
            Intent().apply { putExtra(UPDATED_POLICY_KEY, fragmentViewModel.updatedPolicy) }
        fragment.activity?.setResult(RESULT_OK, resultIntent)
    }

    private fun updateBlockedTextPreference(
        context: PreferenceLifecycleContext,
        isVisible: Boolean,
    ) {
        val textPreference =
            context.findPreference<Preference>(
                SupervisionAppLimitEditorAppBlockedTextPreference.KEY
            )
        textPreference?.isVisible = isVisible
    }

    override fun onResume(context: PreferenceLifecycleContext) {
        if (isContainer(context)) {
            // Navigate back or terminate the Activity if the parental session has expired upon
            // entering this Fragment.
            val isParentAuthExpired =
                Flags.enableSupervisionSettingsSessionUpdates() &&
                    !SupervisionSessionController.getInstance(context)
                        .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            if (isParentAuthExpired) {
                fragment.activity?.finish()
                return
            }
        }
    }

    override fun onPause(context: PreferenceLifecycleContext) {
        if (isContainer(context)) {
            // Whenever the screen is paused (e.g. the user switches to another app), save the
            // updated policy if parent permission is present.
            val isParentAuthActive =
                Flags.enableSupervisionSettingsSessionUpdates() &&
                    SupervisionSessionController.getInstance(context)
                        .isSessionActive(SUPERVISION_AUTH_SESSION_KEY)
            if (isParentAuthActive && fragmentViewModel.updatedPolicy != null) {
                fragmentViewModel.savePolicy(fragmentViewModel.updatedPolicy!!)
                // Save to fragment arguments to survive rotation
                fragment.arguments?.putParcelable(
                    RESTORED_POLICY_KEY,
                    fragmentViewModel.updatedPolicy,
                )
                fragmentViewModel.updatedPolicy = null
            }
        }
    }

    override fun getPreferenceHierarchy(context: Context, coroutineScope: CoroutineScope) =
        preferenceHierarchy(context) {
            +SupervisionAppLimitEditorIntroPreference()
            +UntitledPreferenceCategoryMetadata(
                key = ALLOW_SWITCH_CATEGORY_KEY,
                purpose = R.string.supervision_app_limit_editor_allow_switch_category_purpose,
            ) +=
                {
                    +SupervisionAppLimitEditorAllowSwitchPreference()
                    +SupervisionAppLimitEditorAppBlockedTextPreference()
                }
            +SupervisionAppLimitEditorAllowSwitchPreference()
            +SupervisionAppLimitEditorAppBlockedTextPreference()
            +SupervisionAppLimitEditorAppDetailsPreference()
            +UntitledPreferenceCategoryMetadata(
                key = FOOTER_CATEGORY_KEY,
                purpose = R.string.supervision_app_limit_editor_footer_category_purpose,
            ) +=
                {
                    +SupervisionAppLimitEditorFooterPreference()
                }
        }

    companion object {
        const val KEY = "supervision_app_limit_editor"
        const val ALLOW_SWITCH_CATEGORY_KEY =
            "supervision_app_limit_editor_allow_switch_category_key"
        const val FOOTER_CATEGORY_KEY = "supervision_app_limit_editor_footer_category_key"
        internal const val ARG_PACKAGE_NAME = "arg_package_name"
        internal const val ARG_POLICY = "arg_policy"
        internal const val RESTORED_POLICY_KEY = "restored_policy"
        internal const val UPDATED_POLICY_KEY = "updated_policy"
    }
}

class SystemAppWarningDialogFragment : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return AlertDialog.Builder(requireContext())
            .setMessage(R.string.supervision_app_blocking_dialog_text)
            .setPositiveButton(R.string.supervision_app_blocking_dialog_positive) { _, _ ->
                setFragmentResult(REQUEST_KEY_BLOCK_CONFIRMED, Bundle())
            }
            .setNegativeButton(
                R.string.supervision_app_blocking_dialog_cancel,
                /* listener= */ null,
            )
            .create()
    }

    companion object {
        const val TAG = "SystemAppWarningDialog"
        const val REQUEST_KEY_BLOCK_CONFIRMED = "SystemAppWarningDialogBlockConfirmed"

        fun show(fragmentManager: FragmentManager) {
            SystemAppWarningDialogFragment().show(fragmentManager, TAG)
        }
    }
}
