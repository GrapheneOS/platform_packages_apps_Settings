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
import android.app.supervision.Policy
import android.app.supervision.SupervisionManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import com.android.settings.CatalystFragment
import com.android.settings.CatalystSettingsActivity
import com.android.settings.R
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.core.SubSettingLauncher
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepositoryImpl
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel.FilterOption
import com.android.settingslib.metadata.EXTRA_BINDING_SCREEN_KEY
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceSummaryProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_APPS
import com.android.settingslib.supervision.SupervisionIntentProvider
import com.android.settingslib.widget.UntitledPreferenceCategoryMetadata
import com.android.settingslib.widget.ZeroStatePreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class SupervisionManageAllAppsActivity :
    CatalystSettingsActivity(SupervisionManageAllAppsScreen.KEY)

/** Screen for managing all apps on the device. (Settings > Parental controls > App limits). */
@ProvidePreferenceScreen(SupervisionManageAllAppsScreen.KEY)
open class SupervisionManageAllAppsScreen :
    PreferenceScreenMixin,
    PreferenceLifecycleProvider,
    Preference.OnPreferenceClickListener,
    PreferenceSummaryProvider {
    override fun tags(context: Context) = arrayOf(APP_FUNCTION_APPS)

    private lateinit var fragmentViewModel: ManageAllAppsViewModel
    private lateinit var supervisionCredentialLauncher: ActivityResultLauncher<Intent>
    private lateinit var lifeCycleContext: PreferenceLifecycleContext
    private var supervisionManager: SupervisionManager? = null

    private val supervisionListener =
        object : SupervisionManager.SupervisionListener() {
            override fun onPolicyChanged(policy: Policy) {
                if (policy is PackageUsagePolicy) {
                    fragmentViewModel.updateInstalledApps(policy)
                }
            }
        }

    override val key: String = KEY

    override fun getSummary(context: Context): CharSequence? {
        val supervisionManager =
            context.getSystemService(SupervisionManager::class.java) ?: return null
        if (!supervisionManager.isSupervisionEnabled()) {
            return context.getString(R.string.supervision_app_limits_summary_supervision_disabled)
        }
        val policies = supervisionManager.getPolicies()
        val hasLimits =
            policies.filterIsInstance<PackageUsagePolicy>().any {
                it.type != PackageUsagePolicy.TYPE_ALLOWED
            }
        return if (hasLimits) {
            context.getString(R.string.supervision_app_limits_summary_with_limits)
        } else {
            context.getString(R.string.supervision_app_limits_summary_no_limits)
        }
    }

    override val purpose: Int
        get() = R.string.supervision_manage_all_apps_purpose

    override val title: Int
        get() = R.string.supervision_manage_all_apps_title

    override val icon: Int
        get() = R.drawable.ic_hourglass_empty

    override val highlightMenuKey: Int
        get() = R.string.menu_key_supervision

    override fun getMetricsCategory() = SettingsEnums.SUPERVISION_MANAGE_ALL_APPS

    open fun createRepository(context: Context): SupervisionAppLimitsRepository =
        SupervisionAppLimitsRepositoryImpl(context)

    override fun onCreate(context: PreferenceLifecycleContext) {
        if (!isContainer(context)) return

        lifeCycleContext = context
        val appLimitsRepository = createRepository(context)
        val factory = ManageAllAppsViewModel.Factory(appLimitsRepository)
        val fragment = context.lifecycleOwner as CatalystFragment
        fragmentViewModel =
            ViewModelProvider(fragment, factory).get(ManageAllAppsViewModel::class.java)

        supervisionCredentialLauncher =
            context.registerForActivityResult(StartActivityForResult(), ::onConfirmCredentials)

        supervisionManager = context.getSystemService(SupervisionManager::class.java)
        // Register here instead of onResume()/onStart() to listen to policy changes even when
        // this fragment is in the backstack after a configuration change (e.g. device
        // rotation).
        supervisionManager?.registerSupervisionListener(supervisionListener)

        val preferenceGroup = context.findPreference<PreferenceGroup>(INSTALLED_APPS_GROUP)
        preferenceGroup?.let { group ->
            context.lifecycleScope.launch {
                fragment.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    // Combine sortedApps with sortOption and filterOption because sortedApps is
                    // a StateFlow, and if a sort or filter option change does not alter the
                    // content of the list (e.g., if the filtered list remains empty),
                    // sortedApps will not emit due to StateFlow skipping emissions for
                    // identical values. Combining with sortOption and filterOption ensures that
                    // we always re-bind preferences and zero state whenever sort or filter
                    // option changes.
                    combine(
                            fragmentViewModel.sortedApps,
                            fragmentViewModel.sortOption,
                            fragmentViewModel.filterOption,
                        ) { apps, sortOption, filterOption ->
                            Triple(apps, sortOption, filterOption)
                        }
                        .collect { (apps, sortOption, filterOption) ->
                            val currentPreferences =
                                (0 until group.preferenceCount)
                                    .map { group.getPreference(it) }
                                    .associateBy { it.key }

                            if (apps.isEmpty() && filterOption != FilterOption.ALL) {
                                currentPreferences.forEach { (key, pref) ->
                                    if (key != ZERO_STATE_KEY) {
                                        group.removePreference(pref)
                                    }
                                }
                                val zeroStatePref =
                                    currentPreferences[ZERO_STATE_KEY] as? ZeroStatePreference
                                        ?: ZeroStatePreference(context).apply {
                                            key = ZERO_STATE_KEY
                                            group.addPreference(this)
                                        }
                                when (filterOption) {
                                    FilterOption.BLOCKED -> {
                                        zeroStatePref.setTitle(
                                            R.string.supervision_manage_all_apps_no_blocked_apps
                                        )
                                        zeroStatePref.setIcon(R.drawable.ic_block_24px)
                                    }
                                    FilterOption.WITH_LIMITS -> {
                                        zeroStatePref.setTitle(
                                            R.string.supervision_manage_all_apps_no_apps_with_limits
                                        )
                                        zeroStatePref.setIcon(R.drawable.ic_hourglass_top)
                                    }
                                    else -> {}
                                }
                            } else {
                                val updatedPackageNames = apps.map { it.packageName }.toSet()

                                // Remove preferences that are no longer in the list
                                currentPreferences.forEach { (key, pref) ->
                                    if (key !in updatedPackageNames) {
                                        group.removePreference(pref)
                                    }
                                }
                                apps.forEachIndexed { index, app ->
                                    val pref =
                                        currentPreferences[app.packageName] as? AppLimitPreference
                                            ?: AppLimitPreference(context).apply {
                                                key = app.packageName
                                                setOnPreferenceClickListener(
                                                    this@SupervisionManageAllAppsScreen
                                                )
                                                group.addPreference(this)
                                            }
                                    pref.order = index
                                    pref.setAppItemData(app, sortOption)
                                }
                            }
                        }
                }
            }
        }
    }

    override fun onDestroy(context: PreferenceLifecycleContext) {
        if (!isContainer(context)) return
        supervisionManager?.unregisterSupervisionListener(supervisionListener)
    }

    override fun onActivityResult(
        context: PreferenceLifecycleContext,
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ): Boolean {
        if (requestCode != REQUEST_CODE_APP_LIMIT_EDITOR) {
            return false
        }
        if (resultCode == RESULT_OK) {
            val policy =
                data?.getParcelableExtra(
                    SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY,
                    PackageUsagePolicy::class.java,
                )

            if (policy != null) {
                // Optimistic update
                fragmentViewModel.updateInstalledApps(policy)
            }
        }
        return true
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    fun onConfirmCredentials(result: ActivityResult) {
        if (result.resultCode == RESULT_OK) {
            val fragment = lifeCycleContext.lifecycleOwner as CatalystFragment
            fragmentViewModel.selectedPackageName?.let { pkg ->
                val intent =
                    SubSettingLauncher(lifeCycleContext)
                        .setDestination(CatalystFragment::class.java.name)
                        .setArguments(
                            Bundle().apply {
                                putString(
                                    EXTRA_BINDING_SCREEN_KEY,
                                    SupervisionAppLimitEditorScreen.KEY,
                                )
                                putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, pkg)
                                putParcelable(
                                    SupervisionAppLimitEditorScreen.ARG_POLICY,
                                    fragmentViewModel.installedApps.value
                                        .firstOrNull { it.packageName == pkg }
                                        ?.policy,
                                )
                            }
                        )
                        .setSourceMetricsCategory(getMetricsCategory())
                        .setResultListener(fragment, REQUEST_CODE_APP_LIMIT_EDITOR)
                        .launch()
            }
        }
        fragmentViewModel.selectedPackageName = null
    }

    override fun getPreferenceHierarchy(context: Context, coroutineScope: CoroutineScope) =
        preferenceHierarchy(context) {
            +SupervisionManageAllAppsSortSpinnerPreference { fragmentViewModel } order 1
            +SupervisionManageAllAppsFilterSpinnerPreference { fragmentViewModel } order 2
            +UntitledPreferenceCategoryMetadata(
                INSTALLED_APPS_GROUP,
                R.string.supervision_manage_all_apps_purpose,
            ) order 3
        }

    override fun onPreferenceClick(preference: Preference): Boolean {
        if (preference is AppLimitPreference) {
            fragmentViewModel.selectedPackageName = preference.key
            val intent =
                SupervisionIntentProvider.getConfirmSupervisionCredentialsIntent(lifeCycleContext)
            if (intent != null) {
                supervisionCredentialLauncher.launch(intent)
            }
        }
        return true
    }

    companion object {
        const val KEY = "supervision_manage_all_apps"
        internal const val INSTALLED_APPS_GROUP = "installed_apps_group"
        internal const val REQUEST_CODE_APP_LIMIT_EDITOR = 47392
        internal const val ZERO_STATE_KEY = "zero_state_key"
    }
}
