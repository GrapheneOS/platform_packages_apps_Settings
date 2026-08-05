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

package com.android.settings.accessibility.colorcorrection.ui

import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.provider.Settings.ACTION_COLOR_CORRECTION_SETTINGS
import android.view.View
import androidx.fragment.app.Fragment
import androidx.viewpager.widget.ViewPager
import com.android.graphics.surfaceflinger.flags.Flags
import com.android.internal.accessibility.AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityUtil
import com.android.settings.accessibility.ColorCorrectionSurveyButtonPreference
import com.android.settings.accessibility.FeedbackManager
import com.android.settings.accessibility.ToggleDaltonizerPreferenceFragment
import com.android.settings.accessibility.colorcorrection.data.ColorCorrectionModeDataStore
import com.android.settings.accessibility.shared.ui.AccessibilityShortcutPreference
import com.android.settings.accessibility.shared.ui.FeedbackButtonPreference
import com.android.settings.accessibility.shared.utils.PreviewPagerController
import com.android.settings.core.PreferenceScreenMixin
import com.android.settings.utils.highlightPreference
import com.android.settingslib.R as SettingsLibR
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceCategory
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.metadata.PreferenceLifecycleProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceSummaryProvider
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferenceHierarchy
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_UNCATEGORIZED
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope

// LINT.IfChange
@ProvidePreferenceScreen(ColorCorrectionScreen.KEY)
class ColorCorrectionScreen :
    PreferenceScreenMixin, PreferenceSummaryProvider, PreferenceLifecycleProvider {
    override fun tags(context: Context) = arrayOf(APP_FUNCTION_UNCATEGORIZED)

    override val key: String
        get() = KEY

    // TODO(b/462618020) Catalyst-purpose: replace default purpose with 2 line description
    override val purpose: Int
        get() = R.string.daltonizer_preference_purpose

    override val title: Int
        get() = SettingsLibR.string.accessibility_display_daltonizer_preference_title

    override val icon: Int
        get() = R.drawable.ic_daltonizer

    override val highlightMenuKey: Int
        get() = R.string.menu_key_accessibility

    override val indexable
        get() = true

    override val keywords: Int
        get() = R.string.keywords_color_correction

    private var mainSwitchPreference: ColorCorrectionMainSwitchPreference? = null
    private var intensityPreference: IntensityPreference? = null

    /**
     * Tracks whether color correction was enabled before peeking started, so that we can re-enable
     * it in the database when peeking ends.
     *
     * Note: [enabledBeforePeeking] is in-memory. If the process is killed during peeking, the
     * setting might not be restored. This is considered a rare edge case and can easily be restored
     * by the user revisiting Settings, so this is considered acceptable.
     */
    private var enabledBeforePeeking = false
    private var isPeeking = false

    private var settingsKeyedObserver: KeyedObserver<String>? = null
    private var controllerRef: WeakReference<PreviewPagerController>? = null

    override fun fragmentClass(): Class<out Fragment>? =
        ToggleDaltonizerPreferenceFragment::class.java

    override fun getMetricsCategory() = SettingsEnums.ACCESSIBILITY_TOGGLE_DALTONIZER

    override fun getSummary(context: Context): CharSequence? =
        AccessibilityUtil.getSummary(
            context,
            SETTING_KEY,
            R.string.daltonizer_state_on,
            R.string.daltonizer_state_off,
        )

    override fun onCreate(context: PreferenceLifecycleContext) {
        if (isEntryPoint(context)) {
            val observer =
                KeyedObserver<String> { _, _ -> context.notifyPreferenceChange(bindingKey) }
            val storage = SettingsSecureStore.get(context)
            storage.addObserver(SETTING_KEY, observer, HandlerExecutor.main)
            settingsKeyedObserver = observer
        }
    }

    override fun onResume(context: PreferenceLifecycleContext) {
        if (Flags.improveColorCorrectionNonDesktop() && isEntryPoint(context)) {
            // Set to UNNECESSARY on resume to avoid race conditions:
            // 1. If a user enables color correction on this screen on a clean device (where it was
            //    previously disabled with no shortcuts) before ACTION_PRE_BOOT_COMPLETED fires,
            //    this prevents the receiver from mis-triggering the notification later.
            // 2. If a user is already on this screen and has seen the new content, this prevents
            //    a restore or system update process from triggering a stale migration notification.
            val isPromptStatusUnknown =
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
                    Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN,
                ) == Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNKNOWN
            if (isPromptStatusUnknown) {
                Settings.Secure.putInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS,
                    Settings.Secure.ACCESSIBILITY_COLOR_CORRECTION_PROMPT_STATUS_UNNECESSARY,
                )
            }
        }
    }

    override fun onDestroy(context: PreferenceLifecycleContext) {
        if (isEntryPoint(context)) {
            settingsKeyedObserver?.let {
                val storage = SettingsSecureStore.get(context)
                storage.removeObserver(SETTING_KEY, it)
                settingsKeyedObserver = null
            }
        }
    }

    override fun onStart(context: PreferenceLifecycleContext) {
        super.onStart(context)
        if (Flags.improveColorCorrectionNonDesktop()) {
            val fragment = context.lifecycleOwner as? ToggleDaltonizerPreferenceFragment
            fragment?.let { frag ->
                if (ColorCorrectionPreviewHelper.shouldUseStickyHeader(context)) {
                    val fragmentView = frag.view ?: return@let
                    val existingPager = fragmentView.findViewById<ViewPager>(R.id.preview_pager)
                    val controller = controllerRef?.get()
                    if (existingPager == null) {
                        val headerView = frag.setPinnedHeaderView(R.layout.color_correction_preview)
                        setupPreviewController(context, headerView)
                    } else if (controller == null || controller.viewPager != existingPager) {
                        val headerView = (existingPager.parent as? View) ?: fragmentView
                        setupPreviewController(context, headerView)
                    } else {
                        controller.update()
                    }
                } else {
                    val inlinePref =
                        frag.findPreference<ViewPagerPreviewPreference>(
                            ColorCorrectionPreviewPreference.KEY
                        )
                    inlinePref?.onPeekingChanged = { peeking -> setPeeking(context, peeking) }
                }
            }
        }
    }

    override fun onStop(context: PreferenceLifecycleContext) {
        super.onStop(context)
        if (Flags.improveColorCorrectionNonDesktop()) {
            setPeeking(context, false)
        }
    }

    private fun setupPreviewController(
        context: Context,
        headerView: View,
    ): PreviewPagerController? {
        controllerRef?.get()?.destroy()
        val controller =
            ColorCorrectionPreviewHelper(context) { peeking -> setPeeking(context, peeking) }
                .setup(headerView)
        controllerRef = WeakReference(controller)
        return controller
    }

    /**
     * Sets the peek comparison state.
     *
     * Peeking is active when color correction is enabled but we temporarily disable the color
     * correction filter to show the original colors in the preview. This method freezes the display
     * state of dependent preferences to prevent them from flashing or hiding during this
     * comparison.
     *
     * @param peeking requested peeking state (`true` to start peeking, `false` to end peeking)
     * @return the resulting active peeking state (`true` if peeking is active after this call,
     *   `false` if peeking is inactive or was rejected)
     */
    fun setPeeking(context: Context, peeking: Boolean): Boolean {
        if (peeking) {
            val isEnabled = SettingsSecureStore.get(context).getBoolean(SETTING_KEY) == true
            if (isEnabled) {
                this.isPeeking = true
                enabledBeforePeeking = true
                SettingsSecureStore.get(context).setBoolean(SETTING_KEY, false)
                // Note: Mode preferences (Deuteranomaly, etc.) do not need explicit peeking
                // support.
                // They retrieve their checked states and availability via isMainSwitchOn(), which
                // implicitly supports peeking because the main switch state is frozen to true here.
                mainSwitchPreference?.isPeeking = true
                intensityPreference?.isPeeking = true
                return true
            }
            return false
        } else {
            this.isPeeking = false
            if (enabledBeforePeeking) {
                SettingsSecureStore.get(context).setBoolean(SETTING_KEY, true)
                enabledBeforePeeking = false
            }
            mainSwitchPreference?.isPeeking = false
            intensityPreference?.isPeeking = false
            return false
        }
    }

    override fun getLaunchIntent(context: Context, metadata: PreferenceMetadata?) =
        Intent(ACTION_COLOR_CORRECTION_SETTINGS).apply { highlightPreference(metadata?.key) }

    override fun getPreferenceHierarchy(context: Context, coroutineScope: CoroutineScope) =
        preferenceHierarchy(context) {
            if (Flags.improveColorCorrectionNonDesktop()) {
                if (!ColorCorrectionPreviewHelper.shouldUseStickyHeader(context)) {
                    +ColorCorrectionPreviewPreference()
                }
                val mainSwitch =
                    mainSwitchPreference
                        ?: ColorCorrectionMainSwitchPreference(context).also {
                            mainSwitchPreference = it
                        }
                +mainSwitch

                val appContext = context.applicationContext
                val modeStorage = ColorCorrectionModeDataStore(appContext)
                // Wrap the datastore so that when the main color correction switch is off,
                // all individual color correction modes return false (unselected). This ensures
                // the selection UI is displayed as cleared/empty when disabled.
                val wrappedModeStorage =
                    object : KeyValueStore by modeStorage {
                        override fun <T : Any> getValue(key: String, valueType: Class<T>): T? =
                            if (isMainSwitchOn(appContext)) {
                                modeStorage.getValue(key, valueType)
                            } else {
                                getDisabledValue(valueType)
                            }

                        override fun getBoolean(key: String): Boolean? =
                            if (isMainSwitchOn(appContext)) {
                                modeStorage.getBoolean(key)
                            } else {
                                false
                            }

                        override fun <T : Any> getDefaultValue(
                            key: String,
                            valueType: Class<T>,
                        ): T? =
                            if (isMainSwitchOn(appContext)) {
                                modeStorage.getDefaultValue(key, valueType)
                            } else {
                                getDisabledValue(valueType)
                            }

                        private fun <T : Any> getDisabledValue(valueType: Class<T>): T? {
                            if (
                                valueType == Boolean::class.javaObjectType ||
                                    valueType == Boolean::class.java
                            ) {
                                @Suppress("UNCHECKED_CAST")
                                return false as T
                            }
                            return null
                        }
                    }

                +PreferenceCategory(
                    key = "correction_type_category",
                    title = R.string.color_correction_type_title,
                    purpose = R.string.daltonizer_mode_deuteranomaly_purpose,
                ) +=
                    {
                        +DeuteranomalyModePreference(wrappedModeStorage)
                        +ProtanomalyModePreference(wrappedModeStorage)
                        +TritanomalyModePreference(wrappedModeStorage)
                        +GrayscaleModePreference(wrappedModeStorage)
                    }

                +AvailablePreferenceCategory(
                    key = "intensity_category",
                    purpose = R.string.accessibility_display_daltonizer_saturation_level_purpose,
                    isAvailableProvider = { ctx ->
                        val intensity =
                            intensityPreference
                                ?: IntensityPreference(ctx).also { intensityPreference = it }
                        intensity.isAvailable(ctx)
                    },
                ) +=
                    {
                        val intensity =
                            intensityPreference
                                ?: IntensityPreference(context).also { intensityPreference = it }
                        +intensity
                    }
                +PreferenceCategory(
                    key = "general_categories",
                    purpose = R.string.general_categories_purpose,
                    title = R.string.accessibility_screen_option,
                ) +=
                    {
                        +AccessibilityShortcutPreference(
                            context = context,
                            key = "prf_color_correction_shortcut_enabled",
                            purpose = R.string.daltonizer_shortcut_key_purpose,
                            title = R.string.accessibility_daltonizer_shortcut_title,
                            componentName = DALTONIZER_COMPONENT_NAME,
                            featureName =
                                SettingsLibR.string
                                    .accessibility_display_daltonizer_preference_title,
                            metricsCategory = metricsCategory,
                        )
                    }
                +FooterPreference()
                +FeedbackButtonPreference { FeedbackManager(context, metricsCategory) }
                +ColorCorrectionSurveyButtonPreference(metricsCategory)
            } else {
                +IntroPreference()
                +ColorCorrectionPreviewPreference()
                +ColorCorrectionMainSwitchPreference(context)
                +IntensityPreference(context)
                val modeStorage = ColorCorrectionModeDataStore(context.applicationContext)
                +DeuteranomalyModePreference(modeStorage)
                +ProtanomalyModePreference(modeStorage)
                +TritanomalyModePreference(modeStorage)
                +GrayscaleModePreference(modeStorage)
                +PreferenceCategory(
                    key = "general_categories",
                    purpose = R.string.general_categories_purpose,
                    title = R.string.accessibility_screen_option,
                ) +=
                    {
                        +AccessibilityShortcutPreference(
                            context = context,
                            key = "prf_color_correction_shortcut_enabled",
                            purpose = R.string.daltonizer_shortcut_key_purpose,
                            title = R.string.accessibility_daltonizer_shortcut_title,
                            componentName = DALTONIZER_COMPONENT_NAME,
                            featureName =
                                SettingsLibR.string
                                    .accessibility_display_daltonizer_preference_title,
                            metricsCategory = metricsCategory,
                        )
                    }
                +FooterPreference()
                +FeedbackButtonPreference { FeedbackManager(context, metricsCategory) }
                +ColorCorrectionSurveyButtonPreference(metricsCategory)
            }
        }

    private fun isMainSwitchOn(context: Context): Boolean =
        isPeeking ||
            (SettingsSecureStore.get(context).getBoolean(ColorCorrectionMainSwitchPreference.STORAGE_KEY)
                ?: false)

    private class AvailablePreferenceCategory(
        key: String,
        purpose: Int,
        private val isAvailableProvider: (Context) -> Boolean,
    ) :
        PreferenceCategory(key = key, purpose = purpose, title = 0),
        PreferenceAvailabilityProvider,
        PreferenceLifecycleProvider {

        override val availabilityDescription = "Dynamic category availability"

        override fun getAvailabilityStability() = PreconditionStability.UNSTABLE

        private var observer: KeyedObserver<String?>? = null

        override fun isAvailable(context: Context): Boolean {
            return isAvailableProvider(context)
        }

        override fun onCreate(context: PreferenceLifecycleContext) {
            observer =
                KeyedObserver<String?> { _, _ -> context.notifyPreferenceChange(key) }
                    .apply {
                        val store = SettingsSecureStore.get(context)
                        store.addObserver(
                            ColorCorrectionMainSwitchPreference.STORAGE_KEY,
                            this,
                            HandlerExecutor.main,
                        )
                        store.addObserver(
                            Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER,
                            this,
                            HandlerExecutor.main,
                        )
                    }
        }

        override fun onDestroy(context: PreferenceLifecycleContext) {
            observer?.let {
                val store = SettingsSecureStore.get(context)
                store.removeObserver(ColorCorrectionMainSwitchPreference.STORAGE_KEY, it)
                store.removeObserver(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER, it)
            }
            observer = null
        }
    }

    companion object {
        const val KEY = "daltonizer_preference"
        const val SETTING_KEY = Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED
    }
}
// LINT.ThenChange(ColorCorrectionApiFirstScreen.kt)
