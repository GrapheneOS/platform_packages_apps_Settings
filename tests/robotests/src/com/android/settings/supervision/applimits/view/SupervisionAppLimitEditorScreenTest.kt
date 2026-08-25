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

import android.app.Activity
import android.app.settings.SettingsEnums
import android.app.supervision.PackageUsagePolicy
import android.app.supervision.flags.Flags
import android.content.Context
import android.content.Intent
import android.content.pm.InstallSourceInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Looper.getMainLooper
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.lifecycle.ViewModelProvider
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.supervision.SupervisionSessionController
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.viewmodel.AppLimitEditorViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.utils.StringUtil
import com.android.settingslib.widget.FooterPreference
import com.android.settingslib.widget.IntroPreference
import com.android.settingslib.widget.SelectorWithWidgetPreference
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.androidx.fragment.FragmentController

@ExperimentalCoroutinesApi
@RunWith(AndroidJUnit4::class)
class SupervisionAppLimitEditorScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockRepository = mock<SupervisionAppLimitsRepository>()
    private lateinit var testFragment: CatalystFragment
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val testPackageName = "com.android.settings.test"
    private val testLabel = "testLabel"

    private val preferenceScreenCreator =
        object : SupervisionAppLimitEditorScreen() {
            override fun createRepository(context: Context): SupervisionAppLimitsRepository =
                mockRepository
        }

    private val mockLifeCycleContext =
        mock<PreferenceLifecycleContext>(
            useConstructor = withArguments(context),
            defaultAnswer = CALLS_REAL_METHODS,
        )

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        testFragment = CatalystFragment()
        FragmentController.of(testFragment).create().start().resume()

        val args =
            android.os.Bundle().apply {
                putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                putParcelable(
                    SupervisionAppLimitEditorScreen.ARG_POLICY,
                    PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_ALLOWED)
                        .build(),
                )
            }
        testFragment.arguments = args

        mockLifeCycleContext.stub {
            on { preferenceScreenKey } doReturn SupervisionAppLimitEditorScreen.KEY
            on { lifecycleOwner } doReturn testFragment
            on { lifecycleScope } doReturn TestScope(testDispatcher)
            on { getSystemService(Context.USER_SERVICE) } doReturn mock()
        }
        // Reset the singleton instance to null to ensure that the next call to getInstance will
        // create a new instance.
        SupervisionSessionController.instance = null
    }

    @Test
    fun key() {
        assertThat(preferenceScreenCreator.key).isEqualTo(SupervisionAppLimitEditorScreen.KEY)
    }

    @Test
    fun getMetricsCategory() {
        assertThat(preferenceScreenCreator.getMetricsCategory())
            .isEqualTo(SettingsEnums.SUPERVISION_APP_LIMIT_EDITOR)
    }

    @Test
    fun getPurpose() {
        assertThat(preferenceScreenCreator.purpose)
            .isEqualTo(R.string.supervision_app_limit_editor_purpose)
    }

    @Test
    fun getHighlightMenuKey() {
        assertThat(preferenceScreenCreator.highlightMenuKey)
            .isEqualTo(R.string.menu_key_supervision)
    }

    @Test
    fun onCreate_updatesIntroPreference() {
        val testIcon = ColorDrawable(Color.RED)
        mockInstalledApps(testPackageName, testIcon, testLabel)

        val introPreference = IntroPreference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<IntroPreference>(SupervisionAppLimitEditorIntroPreference.KEY)
            } doReturn introPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(introPreference.title).isEqualTo(testLabel)
        assertThat(introPreference.icon).isEqualTo(testIcon)
    }

    @Test
    fun onCreate_updatesAppDetailsPreference_whenAppStoreNotFound_setsFallbackIntent() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val appDetailsPreference = Preference(mockLifeCycleContext)
        val mockInstallSourceInfo =
            mock<InstallSourceInfo> { on { installingPackageName } doReturn null }
        val mockPackageManager =
            mock<PackageManager> {
                on { getInstallSourceInfo(testPackageName) } doReturn mockInstallSourceInfo
                on { resolveActivity(any(), eq(0)) } doReturn null
            }
        mockLifeCycleContext.stub {
            on { packageManager } doReturn mockPackageManager
            on {
                findPreference<Preference>(SupervisionAppLimitEditorAppDetailsPreference.KEY)
            } doReturn appDetailsPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(appDetailsPreference.intent).isNotNull()
        assertThat(appDetailsPreference.intent?.action)
            .isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(appDetailsPreference.intent?.data.toString())
            .isEqualTo("package:$testPackageName")
    }

    @Test
    fun onCreate_updatesAppDetailsPreference_whenAppStoreFound_setsAppStoreIntent() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val appDetailsPreference = Preference(mockLifeCycleContext)
        val mockInstallSourceInfo =
            mock<InstallSourceInfo> { on { installingPackageName } doReturn "com.android.vending" }
        val mockResolveInfo =
            android.content.pm.ResolveInfo().apply {
                activityInfo =
                    android.content.pm.ActivityInfo().apply {
                        packageName = "com.android.vending"
                        name = "com.android.vending.AssetBrowserActivity"
                    }
            }
        val mockPackageManager =
            mock<PackageManager> {
                on { getInstallSourceInfo(testPackageName) } doReturn mockInstallSourceInfo
                on { resolveActivity(any(), eq(0)) } doReturn mockResolveInfo
            }
        mockLifeCycleContext.stub {
            on { packageManager } doReturn mockPackageManager
            on {
                findPreference<Preference>(SupervisionAppLimitEditorAppDetailsPreference.KEY)
            } doReturn appDetailsPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(appDetailsPreference.intent).isNotNull()
        assertThat(appDetailsPreference.intent?.action).isEqualTo(Intent.ACTION_SHOW_APP_INFO)
        assertThat(appDetailsPreference.intent?.component?.packageName)
            .isEqualTo("com.android.vending")
        assertThat(appDetailsPreference.intent?.getStringExtra(Intent.EXTRA_PACKAGE_NAME))
            .isEqualTo(testPackageName)
    }

    @Test
    fun onCreate_updatesAppDetailsPreference_whenInstallerNotFoundButAppStoreExists_setsFallbackIntent() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val appDetailsPreference = Preference(mockLifeCycleContext)
        // App has no installer
        val mockInstallSourceInfo =
            mock<InstallSourceInfo> { on { installingPackageName } doReturn null }
        // But Play Store is installed on device and handles ACTION_SHOW_APP_INFO generically
        val mockResolveInfo =
            android.content.pm.ResolveInfo().apply {
                activityInfo =
                    android.content.pm.ActivityInfo().apply {
                        packageName = "com.android.vending"
                        name = "com.android.vending.AssetBrowserActivity"
                    }
            }
        val mockPackageManager =
            mock<PackageManager> {
                on { getInstallSourceInfo(testPackageName) } doReturn mockInstallSourceInfo
                on { resolveActivity(any(), eq(0)) } doReturn mockResolveInfo
            }
        mockLifeCycleContext.stub {
            on { packageManager } doReturn mockPackageManager
            on {
                findPreference<Preference>(SupervisionAppLimitEditorAppDetailsPreference.KEY)
            } doReturn appDetailsPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        // Verify it falls back to system App Info instead of opening Play Store generically
        assertThat(appDetailsPreference.intent).isNotNull()
        assertThat(appDetailsPreference.intent?.action)
            .isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(appDetailsPreference.intent?.data.toString())
            .isEqualTo("package:$testPackageName")
    }

    @Test
    fun onCreate_restoresPolicyFromArguments() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val restoredPolicy =
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_BLOCKED).build()
        testFragment.arguments?.putParcelable(
            SupervisionAppLimitEditorScreen.RESTORED_POLICY_KEY,
            restoredPolicy,
        )

        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        assertThat(shadowOf(testFragment.requireActivity()).resultCode)
            .isEqualTo(Activity.RESULT_OK)
        val resultIntent = shadowOf(testFragment.requireActivity()).resultIntent
        assertThat(
                resultIntent?.getParcelableExtra(
                    SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY,
                    PackageUsagePolicy::class.java,
                )
            )
            .isEqualTo(restoredPolicy)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onPause_savesPolicy() {
        runBlocking {
            mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]
            // Subscribe to the flow so it performs mapping
            val job = launch { viewModel.appItem.collect {} }

            viewModel.updateBlockingPolicy(true) // Set a pending change (Block)
            val pendingPolicy = viewModel.updatedPolicy!!

            // Stub getPolicies to return the saved policy upon refresh to simulate a successful
            // save
            mockRepository.stub { onBlocking { getPolicies() } doReturn listOf(pendingPolicy) }

            // Start a real session to satisfy the active session check
            val controller = SupervisionSessionController.getInstance(context)
            controller.startSession(0, SupervisionSessionController.SUPERVISION_AUTH_SESSION_KEY)

            preferenceScreenCreator.onPause(mockLifeCycleContext)
            // Wait for the async save and refresh coroutine to complete
            shadowOf(getMainLooper()).idle()

            verify(mockRepository).setPolicy(pendingPolicy)
            // Verify pending policy is reactively cleared to null after successful save & refresh
            assertThat(viewModel.updatedPolicy).isNull()

            job.cancel()
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onResume_finishesIfSessionExpired() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        // We don't start a session, so session will be inactive.
        preferenceScreenCreator.onCreate(mockLifeCycleContext)

        preferenceScreenCreator.onResume(mockLifeCycleContext)

        assertThat(testFragment.activity?.isFinishing).isTrue()
    }

    @Test
    fun onCreate_updatesSwitchPreference_whenPolicyIsAllowed() {
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_ALLOWED).build(),
        )
        val switchPreference = SwitchPreferenceCompat(context)
        val blockedTextPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorAppBlockedTextPreference.KEY)
            } doReturn blockedTextPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isChecked).isTrue()
        assertThat(blockedTextPreference.isVisible).isFalse()
    }

    @Test
    fun onCreate_updatesSwitchPreference_whenPolicyIsBlocked() {
        val blockedPolicy =
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_BLOCKED).build()
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, blockedPolicy)
        testFragment.arguments =
            android.os.Bundle().apply {
                putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, blockedPolicy)
            }
        val switchPreference =
            SupervisionAppLimitEditorAllowSwitchPreference().createWidget(context)
                as SwitchPreferenceCompat
        val blockedTextPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorAppBlockedTextPreference.KEY)
            } doReturn blockedTextPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isChecked).isFalse()
        assertThat(switchPreference.summaryOff)
            .isEqualTo(context.getString(R.string.supervision_app_limits_blocked_app_summary))
        assertThat(blockedTextPreference.isVisible).isTrue()
    }

    @Test
    fun onCreate_updatesSwitchPreference_whenPolicyIsNull() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, null)
        val switchPreference = SwitchPreferenceCompat(context)
        val blockedTextPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorAppBlockedTextPreference.KEY)
            } doReturn blockedTextPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isChecked).isTrue()
        assertThat(blockedTextPreference.isVisible).isFalse()
    }

    @Test
    fun onPreferenceChange_updatesPolicy() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val switchPreference = SwitchPreferenceCompat(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        switchPreference.callChangeListener(false)

        val resultIntent = shadowOf(testFragment.requireActivity()).resultIntent
        val updatedPolicy =
            resultIntent?.getParcelableExtra(
                SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY,
                PackageUsagePolicy::class.java,
            )
        assertThat(updatedPolicy?.getType()).isEqualTo(PackageUsagePolicy.TYPE_BLOCKED)

        val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]
        assertThat(viewModel.updatedPolicy?.getType()).isEqualTo(PackageUsagePolicy.TYPE_BLOCKED)
    }

    @Test
    fun onCreate_disablesSwitchAndLimitPreferences_whenForceEnabled() {
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            canBeDisabled = false,
        )
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference = SelectorWithWidgetPreference(context)
        val setLimitPreference = SelectorWithWidgetPreference(context)
        val timePickerPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorTimePickerPreference.KEY)
            } doReturn timePickerPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isEnabled).isFalse()
        assertThat(noLimitPreference.isEnabled).isFalse()
        assertThat(setLimitPreference.isEnabled).isFalse()
        assertThat(timePickerPreference.isEnabled).isFalse()
    }

    @Test
    fun onCreate_updatesLimitPreferences_whenAllowedAndNoLimit() {
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_ALLOWED).build(),
        )
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference = SelectorWithWidgetPreference(context)
        val setLimitPreference = SelectorWithWidgetPreference(context)
        val categoryPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorScreen.TIME_LIMIT_CATEGORY_KEY)
            } doReturn categoryPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isChecked).isTrue()
        assertThat(categoryPreference.isVisible).isTrue()
        assertThat(noLimitPreference.isChecked).isTrue()
        assertThat(noLimitPreference.isVisible).isTrue()
        assertThat(setLimitPreference.isChecked).isFalse()
        assertThat(setLimitPreference.isVisible).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onCreate_updatesLimitPreferences_whenAllowedAndSetLimit() {
        val limitPolicy =
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_TIME_LIMIT)
                .setTimeLimit(java.time.Duration.ofHours(2))
                .build()
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, limitPolicy)
        testFragment.arguments =
            android.os.Bundle().apply {
                putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, limitPolicy)
            }
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference = SelectorWithWidgetPreference(context)
        val setLimitPreference = SelectorWithWidgetPreference(context)
        val categoryPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorScreen.TIME_LIMIT_CATEGORY_KEY)
            } doReturn categoryPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isChecked).isTrue()
        assertThat(categoryPreference.isVisible).isTrue()
        assertThat(noLimitPreference.isChecked).isFalse()
        assertThat(noLimitPreference.isVisible).isTrue()
        assertThat(setLimitPreference.isChecked).isTrue()
        assertThat(setLimitPreference.isVisible).isTrue()
    }

    @Test
    fun onCreate_updatesLimitPreferences_whenBlocked() {
        val blockedPolicy =
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_BLOCKED).build()
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, blockedPolicy)
        testFragment.arguments =
            android.os.Bundle().apply {
                putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, blockedPolicy)
            }
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference = SelectorWithWidgetPreference(context)
        val setLimitPreference = SelectorWithWidgetPreference(context)
        val categoryPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorScreen.TIME_LIMIT_CATEGORY_KEY)
            } doReturn categoryPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(switchPreference.isChecked).isFalse()
        assertThat(categoryPreference.isVisible).isFalse()
        assertThat(noLimitPreference.isVisible).isFalse()
        assertThat(setLimitPreference.isVisible).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onLimitPreferenceClick_updatesCheckedStateAndPolicy() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorNoLimitPreference.KEY
            }
        val setLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorSetLimitPreference.KEY
            }
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        // Initial state: No limit is checked
        assertThat(noLimitPreference.isChecked).isTrue()
        assertThat(setLimitPreference.isChecked).isFalse()

        // Click "Set time limit"
        setLimitPreference.onClick()
        shadowOf(getMainLooper()).idle()

        assertThat(noLimitPreference.isChecked).isFalse()
        assertThat(setLimitPreference.isChecked).isTrue()

        // Verify policy in ViewModel is updated to TYPE_TIME_LIMIT
        val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]
        assertThat(viewModel.updatedPolicy?.getType()).isEqualTo(PackageUsagePolicy.TYPE_TIME_LIMIT)
        assertThat(viewModel.updatedPolicy?.getTimeLimit())
            .isEqualTo(java.time.Duration.ofMinutes(15)) // Default 15m

        // Click "No time limit" back
        noLimitPreference.onClick()
        shadowOf(getMainLooper()).idle()

        assertThat(noLimitPreference.isChecked).isTrue()
        assertThat(setLimitPreference.isChecked).isFalse()
        assertThat(viewModel.updatedPolicy).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onLimitPreferenceClick_whenNoLimit_hidesTimePicker() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorNoLimitPreference.KEY
            }
        val setLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorSetLimitPreference.KEY
            }
        val timePickerPreference = Preference(context)
        val categoryPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorNoLimitPreference.KEY)
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorSetLimitPreference.KEY)
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorTimePickerPreference.KEY)
            } doReturn timePickerPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorScreen.TIME_LIMIT_CATEGORY_KEY)
            } doReturn categoryPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        // Initially, no limit is set, so time picker is hidden
        assertThat(timePickerPreference.isVisible).isFalse()

        // Click "Set time limit" -> time picker becomes visible
        setLimitPreference.onClick()
        shadowOf(getMainLooper()).idle()
        assertThat(timePickerPreference.isVisible).isTrue()

        // Click "No limit" -> time picker becomes hidden again
        noLimitPreference.onClick()
        shadowOf(getMainLooper()).idle()
        assertThat(timePickerPreference.isVisible).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onLimitPreferenceClick_whenAlreadySetLimit_showsTimePicker() {
        val limitPolicy =
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_TIME_LIMIT)
                .setTimeLimit(java.time.Duration.ofHours(2))
                .build()
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, limitPolicy)
        testFragment =
            CatalystFragment().apply {
                arguments =
                    android.os.Bundle().apply {
                        putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                        putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, limitPolicy)
                    }
            }
        FragmentController.of(testFragment).create().start().resume()

        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorNoLimitPreference.KEY
            }
        val setLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorSetLimitPreference.KEY
            }
        val timePickerPreference = Preference(context)
        val categoryPreference = Preference(context)
        mockLifeCycleContext.stub {
            on { lifecycleOwner } doReturn testFragment
            on { childFragmentManager } doReturn testFragment.childFragmentManager
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorNoLimitPreference.KEY)
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorSetLimitPreference.KEY)
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorTimePickerPreference.KEY)
            } doReturn timePickerPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorScreen.TIME_LIMIT_CATEGORY_KEY)
            } doReturn categoryPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        // Time limit is set, so setLimitPreference is checked and timePicker is open by default
        assertThat(setLimitPreference.isChecked).isTrue()
        assertThat(timePickerPreference.isVisible).isTrue()

        // Click "No limit" -> time picker becomes hidden
        noLimitPreference.onClick()
        shadowOf(getMainLooper()).idle()

        assertThat(setLimitPreference.isChecked).isFalse()
        assertThat(timePickerPreference.isVisible).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun updatedPolicyFlow_updatesSummaryAndSetsResult() {
        runBlocking {
            mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
            val setLimitPreference = SelectorWithWidgetPreference(context)
            mockLifeCycleContext.stub {
                on {
                    findPreference<SelectorWithWidgetPreference>(
                        SupervisionAppLimitEditorSetLimitPreference.KEY
                    )
                } doReturn setLimitPreference
            }

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]

            // Trigger a change that updates updatedPolicyFlow
            val newLimit = java.time.Duration.ofMinutes(30)
            viewModel.updateLimitPolicy(PackageUsagePolicy.TYPE_TIME_LIMIT, newLimit)
            shadowOf(getMainLooper()).idle()

            // Verify summary is updated
            val expectedSummary =
                StringUtil.getIcuPluralsString(
                    context,
                    30,
                    R.string.supervision_app_limit_usage_summary_minutes,
                )
            assertThat(setLimitPreference.summary.toString()).isEqualTo(expectedSummary)

            // Verify activity result is set with the new policy
            val resultIntent = shadowOf(testFragment.requireActivity()).resultIntent
            val updatedPolicy =
                resultIntent?.getParcelableExtra(
                    SupervisionAppLimitEditorScreen.UPDATED_POLICY_KEY,
                    PackageUsagePolicy::class.java,
                )
            assertThat(updatedPolicy?.getType()).isEqualTo(PackageUsagePolicy.TYPE_TIME_LIMIT)
            assertThat(updatedPolicy?.getTimeLimit()).isEqualTo(newLimit)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun onCreate_updatesLimitPreferenceSummary_whenTimeLimitSet() {
        val limitPolicy =
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_TIME_LIMIT)
                .setTimeLimit(Duration.ofHours(2))
                .build()
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, limitPolicy)
        testFragment.arguments =
            android.os.Bundle().apply {
                putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, limitPolicy)
            }
        val setLimitPreference = SelectorWithWidgetPreference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        val expectedSummary =
            StringUtil.getIcuPluralsString(
                context,
                2,
                R.string.supervision_app_limit_usage_summary_hours,
            )
        assertThat(setLimitPreference.summary?.toString()).isEqualTo(expectedSummary)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_MODES)
    fun onCreate_updatesUnlimitedPreferenceVisibility_whenAllowedAndFlagEnabled() {
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_ALLOWED).build(),
        )
        val unlimitedTimePreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorUnlimitedTimePreference.KEY
            }

        mockLifeCycleContext.stub {
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorUnlimitedTimePreference.KEY
                )
            } doReturn unlimitedTimePreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(unlimitedTimePreference.isVisible).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun updateLimitPolicy_nullLimit_reusesOriginalLimit() {
        runBlocking {
            // Set up original policy with 45 minutes limit
            val originalLimit = Duration.ofMinutes(45)
            val originalPolicy =
                PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_TIME_LIMIT)
                    .setTimeLimit(originalLimit)
                    .build()
            mockInstalledApps(
                testPackageName,
                ColorDrawable(Color.RED),
                testLabel,
                policy = originalPolicy,
            )

            // Pass the original policy in arguments as well
            val args =
                android.os.Bundle().apply {
                    putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                    putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, originalPolicy)
                }
            testFragment.arguments = args

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]

            // Call updateLimitPolicy with null limit (simulating toggling back to limit)
            viewModel.updateLimitPolicy(PackageUsagePolicy.TYPE_TIME_LIMIT, null)
            shadowOf(getMainLooper()).idle()

            // Verify that the updated policy reuses the original 45 minutes limit, not 15 minutes.
            // Since it matches the original policy, updatedPolicy should be null (no pending
            // changes).
            assertThat(viewModel.updatedPolicy).isNull()
            // But the internal UI state must be correctly set to the original 45 minutes.
            assertThat(viewModel.timeLimit.value).isEqualTo(originalLimit)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun updateLimitPolicy_togglingPreservesUnsavedLimit() {
        runBlocking {
            // Start with an allowed app (no limit)
            val originalPolicy =
                PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_ALLOWED).build()
            mockInstalledApps(
                testPackageName,
                ColorDrawable(Color.RED),
                testLabel,
                policy = originalPolicy,
            )

            val args =
                android.os.Bundle().apply {
                    putString(SupervisionAppLimitEditorScreen.ARG_PACKAGE_NAME, testPackageName)
                    putParcelable(SupervisionAppLimitEditorScreen.ARG_POLICY, originalPolicy)
                }
            testFragment.arguments = args

            preferenceScreenCreator.onCreate(mockLifeCycleContext)
            shadowOf(getMainLooper()).idle()

            val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]

            // 1. Set limit to 45 minutes (unsaved)
            val newLimit = Duration.ofMinutes(45)
            viewModel.updateLimitPolicy(PackageUsagePolicy.TYPE_TIME_LIMIT, newLimit)
            shadowOf(getMainLooper()).idle()

            // 2. Toggle to Blocked (unsaved)
            viewModel.updateBlockingPolicy(isBlocked = true)
            shadowOf(getMainLooper()).idle()

            // 3. Toggle back to "Set time limit" (unblock first, then set limit with null)
            viewModel.updateBlockingPolicy(isBlocked = false)
            viewModel.updateLimitPolicy(PackageUsagePolicy.TYPE_TIME_LIMIT, null)
            shadowOf(getMainLooper()).idle()

            // Verify that the updated policy preserves the unsaved 45 minutes limit
            val updatedPolicy = viewModel.updatedPolicy
            assertThat(updatedPolicy?.getType()).isEqualTo(PackageUsagePolicy.TYPE_TIME_LIMIT)
            assertThat(updatedPolicy?.getTimeLimit()).isEqualTo(newLimit)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_PACKAGE_USAGE_APIS)
    fun initPreferences_appCannotBeDisabled_updatesFooterTitle() {
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            canBeDisabled = false,
        )
        val footerPreference = FooterPreference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<Preference>(SupervisionAppLimitEditorFooterPreference.KEY)
            } doReturn footerPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(footerPreference.title.toString())
            .isEqualTo(
                context.getString(R.string.supervision_app_limit_editor_restricted_app_footer_title)
            )
    }

    @Test
    fun onDestroy_clearsPreferenceReferences() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val switchPreference = SwitchPreferenceCompat(context)
        val noLimitPreference = SelectorWithWidgetPreference(context)
        val setLimitPreference = SelectorWithWidgetPreference(context)
        val timePickerPreference = Preference(context)
        mockLifeCycleContext.stub {
            on {
                findPreference<SwitchPreferenceCompat>(
                    SupervisionAppLimitEditorAllowSwitchPreference.KEY
                )
            } doReturn switchPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<Preference>(SupervisionAppLimitEditorTimePickerPreference.KEY)
            } doReturn timePickerPreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        assertThat(preferenceScreenCreator.allowSwitchPreference).isNotNull()
        assertThat(preferenceScreenCreator.noLimitPreference).isNotNull()
        assertThat(preferenceScreenCreator.setLimitPreference).isNotNull()
        assertThat(preferenceScreenCreator.timePickerPreference).isNotNull()

        preferenceScreenCreator.onDestroy(mockLifeCycleContext)

        assertThat(preferenceScreenCreator.allowSwitchPreference).isNull()
        assertThat(preferenceScreenCreator.noLimitPreference).isNull()
        assertThat(preferenceScreenCreator.setLimitPreference).isNull()
        assertThat(preferenceScreenCreator.timePickerPreference).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_MODES)
    fun onUnlimitedTimePreferenceClick_updatesCheckedStateAndSummary() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val noLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorNoLimitPreference.KEY
            }
        val setLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorSetLimitPreference.KEY
            }
        val unlimitedTimePreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorUnlimitedTimePreference.KEY
            }

        mockLifeCycleContext.stub {
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorSetLimitPreference.KEY
                )
            } doReturn setLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorUnlimitedTimePreference.KEY
                )
            } doReturn unlimitedTimePreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        unlimitedTimePreference.onClick()
        shadowOf(getMainLooper()).idle()

        assertThat(unlimitedTimePreference.isChecked).isTrue()
        assertThat(unlimitedTimePreference.summary)
            .isEqualTo(
                context.getString(R.string.supervision_app_limit_editor_unlimited_time_summary)
            )
        assertThat(noLimitPreference.isChecked).isFalse()
        assertThat(setLimitPreference.isChecked).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_MODES)
    fun onNoLimitPreferenceClick_resetsUnlimitedTimePreferenceState() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel)
        val noLimitPreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorNoLimitPreference.KEY
            }
        val unlimitedTimePreference =
            SelectorWithWidgetPreference(context).apply {
                key = SupervisionAppLimitEditorUnlimitedTimePreference.KEY
            }

        mockLifeCycleContext.stub {
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorNoLimitPreference.KEY
                )
            } doReturn noLimitPreference
            on {
                findPreference<SelectorWithWidgetPreference>(
                    SupervisionAppLimitEditorUnlimitedTimePreference.KEY
                )
            } doReturn unlimitedTimePreference
        }

        preferenceScreenCreator.onCreate(mockLifeCycleContext)
        shadowOf(getMainLooper()).idle()

        unlimitedTimePreference.onClick()
        shadowOf(getMainLooper()).idle()

        noLimitPreference.onClick()
        shadowOf(getMainLooper()).idle()

        assertThat(unlimitedTimePreference.isChecked).isFalse()
        assertThat(unlimitedTimePreference.summary).isNull()
    }

    private fun mockInstalledApps(
        packageName: String,
        icon: Drawable,
        appName: String,
        policy: PackageUsagePolicy? =
            PackageUsagePolicy.Builder(packageName, PackageUsagePolicy.TYPE_ALLOWED).build(),
        canBeDisabled: Boolean = true,
    ) {
        val app =
            AppItemData(
                appName = appName,
                packageName = packageName,
                icon = icon,
                installationTime = java.time.Instant.ofEpochMilli(1000L),
                policy = policy,
            )
        mockRepository.stub {
            onBlocking { getAppData(eq(testPackageName), anyOrNull(), any()) } doReturn app
            onBlocking { canBeDisabled(eq(testPackageName)) } doReturn canBeDisabled
        }
    }
}
