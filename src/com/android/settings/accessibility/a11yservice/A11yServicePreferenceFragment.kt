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

package com.android.settings.accessibility.a11yservice

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import com.android.settings.accessibility.AccessibilityServiceUtils.writeConfigDefaultAccessibilityServiceShortcutTargetIfNeeded
import com.android.settings.accessibility.AccessibilitySettings
import com.android.settings.accessibility.AccessibilityStatsLogUtils
import com.android.settings.accessibility.a11yservice.ui.A11yServiceScreen
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.extensions.getComponentName
import com.android.settings.accessibility.extensions.isServiceEnabled
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.flags.Flags
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.metadata.CatalystFlagProviderFactory
import com.android.settingslib.metadata.EXTRA_BINDING_SCREEN_ARGS
import com.android.settingslib.metadata.ValidatedKeyParameters

/** Fragment that shows the detail screen of an AccessibilityService */
open class A11yServicePreferenceFragment : DashboardFragment() {
    private val tag = A11yServicePreferenceFragment::class.simpleName
    private var disabledStateLogged = false
    private var startTimeMillisForLogging = 0L
    private var serviceInfo: AccessibilityServiceInfo? = null

    private val packageRemovedReceiver by lazy {
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent) {
                val packageName = intent.data?.schemeSpecificPart
                if (serviceInfo?.componentName?.packageName == packageName) {
                    finish()
                }
            }
        }
    }

    private val contentObserver: ContentObserver by lazy {
        object : ContentObserver(Looper.myLooper()?.run { Handler(/* async= */ false) }) {
            override fun onChange(selfChange: Boolean) {
                context?.run {
                    if (serviceInfo?.isServiceEnabled(this) == false) {
                        logDisabledState(serviceInfo?.componentName?.packageName)
                    }
                }
            }
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        val componentName = getFeatureComponentName()
        serviceInfo =
            AccessibilityRepositoryProvider.get(context).getAccessibilityServiceInfo(componentName)
        if (serviceInfo == null) {
            finish()
            return
        }

        serviceInfo?.let {
            writeConfigDefaultAccessibilityServiceShortcutTargetIfNeeded(
                requireContext(),
                it.componentName,
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startTimeMillisForLogging =
            arguments?.getLong(AccessibilitySettings.EXTRA_TIME_FOR_LOGGING) ?: 0L
        if (savedInstanceState?.containsKey(KEY_HAS_LOGGED) == true) {
            disabledStateLogged = savedInstanceState.getBoolean(KEY_HAS_LOGGED)
        }

        registerPackageRemoveReceiver()

        requireContext()
            .contentResolver
            .registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),
                false,
                contentObserver,
            )
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterPackageRemoveReceiver()
        requireContext().contentResolver.unregisterContentObserver(contentObserver)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (startTimeMillisForLogging > 0) {
            outState.putBoolean(KEY_HAS_LOGGED, disabledStateLogged)
        }
    }

    private fun getFeatureComponentName(): ComponentName {
        return requireNotNull(
            getFragmentArguments().getComponentName(AccessibilitySettings.EXTRA_COMPONENT_NAME)
        )
    }

    override fun getPreferenceScreenResId(): Int {
        return 0
    }

    override fun getLogTag(): String? {
        return tag
    }

    override fun getMetricsCategory(): Int {
        return featureFactory.accessibilityPageIdFeatureProvider.getCategory(
            getFeatureComponentName()
        )
    }

    private fun registerPackageRemoveReceiver() {
        val filter = IntentFilter(Intent.ACTION_PACKAGE_REMOVED)
        filter.addDataScheme("package")
        context?.registerReceiver(packageRemovedReceiver, filter)
    }

    private fun unregisterPackageRemoveReceiver() {
        context?.unregisterReceiver(packageRemovedReceiver)
    }

    private fun logDisabledState(packageName: String?) {
        if (startTimeMillisForLogging > 0 && !disabledStateLogged) {
            AccessibilityStatsLogUtils.logDisableNonA11yCategoryService(
                packageName,
                SystemClock.elapsedRealtime() - startTimeMillisForLogging,
            )
            disabledStateLogged = true
        }
    }

    override fun getPreferenceScreenBindingKey(context: Context): String? {
        return A11yServiceScreen.Companion.KEY
    }

    @Deprecated(
        "This method will be removed once the catalyst framework stops passing the arguments as a bundle. Use getPreferenceScreenBindingKeyParameters instead."
    )
    override fun getPreferenceScreenBindingArgs(context: Context): Bundle? {
        return if (
            Flags.catalystUseStringBundle() ||
                CatalystFlagProviderFactory.catalystUseKeyParameters()
        ) {
            Bundle(1).apply {
                putString(
                    AccessibilitySettings.EXTRA_COMPONENT_NAME,
                    getFeatureComponentName().flattenToString(),
                )
            }
        } else {
            getFragmentArguments()
        }
    }

    override fun getPreferenceScreenBindingKeyParameters(
        context: Context
    ): ValidatedKeyParameters? {
        return A11yServiceScreen.Companion.parametersSchema.prepare(
            AccessibilitySettings.EXTRA_COMPONENT_NAME to
                getFeatureComponentName().flattenToString()
        )
    }

    /**
     * Retrieves the fragment arguments.
     *
     * If the arguments contain PreferenceScreenBindingKeyProviderKt#EXTRA_BINDING_SCREEN_ARGS the
     * nested bundle associated with that key will be returned. Otherwise, the original arguments
     * are returned.
     *
     * @return The fragment arguments, or the nested arguments if
     *   PreferenceScreenBindingKeyProviderKt#EXTRA_BINDING_SCREEN_ARGS is present.
     * @throws NullPointerException if the initial arguments are null or if the nested argument are
     *   null
     */
    private fun getFragmentArguments(): Bundle {
        var arguments: Bundle = requireArguments()
        if (arguments.containsKey(EXTRA_BINDING_SCREEN_ARGS)) {
            arguments = requireNotNull(arguments.getBundle(EXTRA_BINDING_SCREEN_ARGS))
        }
        return arguments
    }

    companion object {
        @VisibleForTesting const val KEY_HAS_LOGGED = "has_logged"
    }
}
