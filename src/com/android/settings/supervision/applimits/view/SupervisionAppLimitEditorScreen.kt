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
import android.app.settings.SettingsEnums
import android.app.supervision.PackageUsagePolicy
import android.app.supervision.flags.Flags
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.supervision.SupervisionSessionController
import com.android.settings.supervision.SupervisionSessionController.Companion.SUPERVISION_AUTH_SESSION_KEY
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepositoryImpl
import com.android.settings.supervision.applimits.viewmodel.AppLimitEditorViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceTitleProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import com.android.settingslib.widget.IntroPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@ProvidePreferenceScreen(SupervisionAppLimitEditorScreen.KEY)
open class SupervisionAppLimitEditorScreen :
    PreferenceScreenMixin, PreferenceLifecycleProvider, PreferenceTitleProvider {
    private lateinit var packageName: String
    private lateinit var fragmentViewModel: AppLimitEditorViewModel
    private lateinit var repository: SupervisionAppLimitsRepository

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
            val fragment = context.lifecycleOwner as CatalystFragment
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

            context.lifecycleScope.launch {
                fragment.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    fragmentViewModel.appItem.collect { appItem ->
                        if (appItem != null) {
                            val intro =
                                context.findPreference<IntroPreference>(
                                    SupervisionAppLimitEditorIntroPreference.KEY
                                )
                            intro?.let {
                                it.title = appItem.appName
                                it.setAppIcon(appItem.icon!!)
                            }
                            val switch =
                                context.findPreference<SwitchPreferenceCompat>(
                                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                                )
                            switch?.let {
                                it.isChecked =
                                    appItem.policy?.getType() == PackageUsagePolicy.TYPE_ALLOWED ||
                                        appItem.policy == null
                            }
                            switch?.setOnPreferenceChangeListener { _, newValue ->
                                val isEnabled = newValue as Boolean
                                fragmentViewModel.updateBlockingPolicy(!isEnabled)

                                // Update the activity result with the updated policy.
                                val resultIntent =
                                    Intent().apply {
                                        putExtra(
                                            UPDATED_POLICY_KEY,
                                            fragmentViewModel.updatedPolicy,
                                        )
                                    }
                                fragment.activity?.setResult(RESULT_OK, resultIntent)

                                true
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume(context: PreferenceLifecycleContext) {
        if (isContainer(context)) {
            val fragment = context.lifecycleOwner as CatalystFragment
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
                val fragment = context.lifecycleOwner as CatalystFragment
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
            +SupervisionAppLimitEditorAllowSwitchPreference()
        }

    companion object {
        const val KEY = "supervision_app_limit_editor"
        internal const val ARG_PACKAGE_NAME = "arg_package_name"
        internal const val ARG_POLICY = "arg_policy"
        internal const val RESTORED_POLICY_KEY = "restored_policy"
        internal const val UPDATED_POLICY_KEY = "updated_policy"
    }
}
