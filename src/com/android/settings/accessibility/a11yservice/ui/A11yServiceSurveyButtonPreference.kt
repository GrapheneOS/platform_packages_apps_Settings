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
package com.android.settings.accessibility.a11yservice.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import com.android.internal.accessibility.util.AccessibilityUtils
import com.android.settings.accessibility.AccessibilityUtil
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.shared.data.AccessibilityShortcutDataStore
import com.android.settings.accessibility.shared.ui.BaseSurveyButtonPreference
import com.android.settingslib.core.instrumentation.Instrumentable.METRICS_CATEGORY_UNKNOWN
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

class A11yServiceSurveyButtonPreference(
    private val serviceInfo: AccessibilityServiceInfo,
    private var dataStore: AccessibilityShortcutDataStore? = null,
    metricsCategory: Int = METRICS_CATEGORY_UNKNOWN,
) : BaseSurveyButtonPreference(metricsCategory) {

    private var settingsKeyedObserver: KeyedObserver<String>? = null

    override val surveyKey: String
        get() =
            when (serviceInfo.componentName) {
                AccessibilityUtils.ACCESSIBILITY_MENU_IN_SYSTEM -> A11Y_MENU_SURVEY_KEY
                else -> A11Y_SERVICE_SURVEY_DEFAULT_EMPTY_KEY
            }

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun onStart(context: PreferenceLifecycleContext) {
        settingsKeyedObserver = KeyedObserver { _, _ ->
            context.notifyPreferenceChange(key)
            scheduleSurvey(context)
        }
        dataStore?.addObserver(key, settingsKeyedObserver!!, HandlerExecutor.main)
    }

    override fun onStop(context: PreferenceLifecycleContext) {
        settingsKeyedObserver?.let {
            dataStore?.removeObserver(key, it)
            settingsKeyedObserver = null
        }
    }

    override fun isSurveyConditionMet(context: Context): Boolean {
        val isEnableA11yMenuSurvey = Flags.enableA11yMenuSurvey()

        // We allow the 0P application to launch the survey only.
        // Therefore, others won't be able to start a survey if they get the key.
        val isSystemApp = AccessibilityUtil.isSystemApp(serviceInfo)
        val hasValidKey = surveyKey != A11Y_SERVICE_SURVEY_DEFAULT_EMPTY_KEY
        val isShortcutEnabled = dataStore?.getBoolean(key) == true
        return isEnableA11yMenuSurvey && isSystemApp && hasValidKey && isShortcutEnabled
    }

    override val availabilityDescription = UI_ONLY_PREFERENCE

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    companion object {
        const val A11Y_MENU_SURVEY_KEY = "A11yMenuUser"
        const val A11Y_SERVICE_SURVEY_DEFAULT_EMPTY_KEY = ""

        @JvmStatic
        fun create(
            context: Context,
            serviceInfo: AccessibilityServiceInfo,
        ): A11yServiceSurveyButtonPreference {
            return A11yServiceSurveyButtonPreference(
                serviceInfo,
                AccessibilityShortcutDataStore(context, serviceInfo.componentName),
            )
        }
    }
}
