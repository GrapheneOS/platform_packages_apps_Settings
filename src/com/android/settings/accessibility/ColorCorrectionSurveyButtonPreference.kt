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

package com.android.settings.accessibility

import android.content.Context
import android.provider.Settings
import com.android.internal.accessibility.AccessibilityShortcutController
import com.android.settings.accessibility.shared.data.ToggleFeatureDataStore
import com.android.settings.accessibility.shared.ui.BaseSurveyButtonPreference
import com.android.settingslib.core.instrumentation.Instrumentable.METRICS_CATEGORY_UNKNOWN
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

class ColorCorrectionSurveyButtonPreference(metricsCategory: Int = METRICS_CATEGORY_UNKNOWN) :
    BaseSurveyButtonPreference(metricsCategory) {

    private lateinit var dataStore: KeyValueStore
    private var settingsObserver: KeyedObserver<String?>? = null

    override val surveyKey: String = SURVEY_KEY

    override val availabilityDescription = UI_ONLY_PREFERENCE

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun onCreate(context: PreferenceLifecycleContext) {
        dataStore =
            ToggleFeatureDataStore(
                AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME,
                SettingsSecureStore.get(context),
            )
        super.onCreate(context)
    }

    override fun onStart(context: PreferenceLifecycleContext) {
        super.onStart(context)
        settingsObserver?.let { dataStore.removeObserver(KEY, it) }
        settingsObserver =
            KeyedObserver<String?> { _, _ ->
                    context.notifyPreferenceChange(key)
                    scheduleSurvey(context)
                }
                .also { observer -> dataStore.addObserver(KEY, observer, HandlerExecutor.main) }
    }

    override fun onStop(context: PreferenceLifecycleContext) {
        super.onStop(context)
        settingsObserver?.let { dataStore.removeObserver(KEY, it) }
        settingsObserver = null
    }

    override fun isSurveyConditionMet(context: Context): Boolean =
        Flags.enableColorCorrectionSurvey() && ::dataStore.isInitialized && dataStore.contains(KEY)

    override fun scheduleSurvey(context: Context) {
        val settingsEnabled = ::dataStore.isInitialized && dataStore.getBoolean(KEY) == true

        if (isAvailable(context) && settingsEnabled) {
            surveyManager?.scheduleSurveyNotification()
        } else {
            surveyManager?.cancelSurveyNotification()
        }
    }

    companion object {
        const val SURVEY_KEY = "A11yColorCorrectionUser"
        const val KEY = Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED
    }
}
