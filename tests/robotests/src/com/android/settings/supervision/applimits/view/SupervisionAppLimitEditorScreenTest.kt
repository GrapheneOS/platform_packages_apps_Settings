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
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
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
import com.android.settingslib.widget.IntroPreference
import com.google.common.truth.Truth.assertThat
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
            on { childFragmentManager } doReturn testFragment.childFragmentManager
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

            viewModel.updateBlockingPolicy(true) // Set a pending change
            val pendingPolicy = viewModel.updatedPolicy!!

            // Start a real session to satisfy the active session check
            val controller = SupervisionSessionController.getInstance(context)
            controller.startSession(0, SupervisionSessionController.SUPERVISION_AUTH_SESSION_KEY)

            preferenceScreenCreator.onPause(mockLifeCycleContext)

            verify(mockRepository).setPolicy(pendingPolicy)
            // Verify pending policy is cleared to avoid double-saves
            assertThat(viewModel.updatedPolicy).isNull()

            job.cancel()
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    fun onResume_finishesIfSessionExpired() {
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
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            PackageUsagePolicy.Builder(testPackageName, PackageUsagePolicy.TYPE_BLOCKED).build(),
        )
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
    fun onCreate_disablesSwitch_whenForceEnabled() {
        mockInstalledApps(
            testPackageName,
            ColorDrawable(Color.RED),
            testLabel,
            canBeDisabled = false,
        )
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

        assertThat(switchPreference.isEnabled).isFalse()
    }

    @Test
    fun onPreferenceChange_disableSystemApp_showsWarningDialogAndRejectsChange() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, isSystemApp = true)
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

        val viewModel = ViewModelProvider(testFragment)[AppLimitEditorViewModel::class.java]

        val fragmentManager = testFragment.childFragmentManager
        assertThat(fragmentManager.findFragmentByTag(SystemAppWarningDialogFragment.TAG)).isNull()

        val result = switchPreference.callChangeListener(false)
        shadowOf(getMainLooper()).idle()

        assertThat(result).isFalse()
        val dialogFragment =
            fragmentManager.findFragmentByTag(SystemAppWarningDialogFragment.TAG) as? DialogFragment
        assertThat(dialogFragment).isNotNull()
        val dialog = dialogFragment?.dialog as? AlertDialog
        assertThat(dialog).isNotNull()

        val messageView = dialog?.findViewById<TextView>(android.R.id.message)
        assertThat(messageView?.text)
            .isEqualTo(context.getString(R.string.supervision_app_blocking_dialog_text))

        val positiveButton = dialog?.getButton(AlertDialog.BUTTON_POSITIVE)
        assertThat(positiveButton?.text)
            .isEqualTo(context.getString(R.string.supervision_app_blocking_dialog_positive))

        val negativeButton = dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)
        assertThat(negativeButton?.text)
            .isEqualTo(context.getString(R.string.supervision_app_blocking_dialog_cancel))
    }

    @Test
    fun onPreferenceChange_disableNonSystemApp_acceptsChange() {
        mockInstalledApps(testPackageName, ColorDrawable(Color.RED), testLabel, isSystemApp = false)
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

        val fragmentManager = testFragment.childFragmentManager
        assertThat(fragmentManager.findFragmentByTag(SystemAppWarningDialogFragment.TAG)).isNull()

        val result = switchPreference.callChangeListener(false)

        assertThat(result).isTrue()
        assertThat(fragmentManager.findFragmentByTag(SystemAppWarningDialogFragment.TAG)).isNull()
        assertThat(switchPreference.summaryOff)
            .isEqualTo(context.getString(R.string.supervision_app_limits_blocked_app_summary))
        assertThat(blockedTextPreference.isVisible).isTrue()
    }

    private fun mockInstalledApps(
        packageName: String,
        icon: Drawable,
        appName: String,
        policy: PackageUsagePolicy? =
            PackageUsagePolicy.Builder(packageName, PackageUsagePolicy.TYPE_ALLOWED).build(),
        canBeDisabled: Boolean = true,
        isSystemApp: Boolean = false,
    ) {
        val app =
            AppItemData(
                appName = appName,
                packageName = packageName,
                icon = icon,
                installationTime = java.time.Instant.ofEpochMilli(1000L),
                policy = policy,
                isSystemApp = isSystemApp,
            )
        mockRepository.stub {
            onBlocking { getAppData(eq(testPackageName), anyOrNull(), any()) } doReturn app
            onBlocking { canBeDisabled(eq(testPackageName)) } doReturn canBeDisabled
        }
    }
}
