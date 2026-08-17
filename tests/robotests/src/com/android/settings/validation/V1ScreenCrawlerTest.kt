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

package com.android.settings.validation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.PreferenceScreenCollector
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settingslib.metadata.BooleanValuePreference
import com.android.settingslib.metadata.DiscreteIntValue
import com.android.settingslib.metadata.DiscreteStringValue
import com.android.settingslib.metadata.DiscreteTextValue
import com.android.settingslib.metadata.DiscreteValue
import com.android.settingslib.metadata.FloatValuePreference
import com.android.settingslib.metadata.IntRangeValuePreference
import com.android.settingslib.metadata.LongValuePreference
import com.android.settingslib.metadata.METADATA_IN_UI
import com.android.settingslib.metadata.PersistentPreference
import com.android.settingslib.metadata.PreferenceHierarchy
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceScreenMetadata
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.isSetAllowed
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.preference.PreferenceScreenCreator
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class V1ScreenCrawlerTest {

    private lateinit var context: Context
    private val coroutineScope = CoroutineScope(Dispatchers.Unconfined)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        FakeFeatureFactory.setupForTest()
    }

    @Test
    fun extractV1ScreensAndPreferences() {
        val screensArray = JSONArray()
        val preferencesArray = JSONArray()

        val factories = PreferenceScreenCollector.get()
        factories.forEach { screenKey, factory ->
            val screenMetadata =
                try {
                    factory.create(context)
                } catch (e: Throwable) {
                    println("Skipping screen $screenKey due to instantiation error: ${e.message}")
                    null
                }

            if (screenMetadata != null) {
                // Include all screens (both V1 and V2, including UI-only) as valid navigable
                // targets
                val screenJson = JSONObject()
                screenJson.put("item_name", screenKey)
                screenJson.put("file_name", "${screenMetadata.javaClass.simpleName}.kt")
                screenJson.put(
                    "intent",
                    "Intent { act=com.android.settings.action.LAUNCH_SETTINGS_PAGES pkg=com.android.settings (has extras) } extras={screen_key=$screenKey, :settings:fragment_args_key=$screenKey}",
                )
                screensArray.put(screenJson)

                // For V1 screens, crawl preference hierarchy for leaf preferences
                if (
                    screenMetadata is PreferenceScreenCreator &&
                        screenMetadata !is PreferencesApiScreen
                ) {
                    try {
                        val hierarchy =
                            screenMetadata.getPreferenceHierarchy(context, coroutineScope)
                        val collectedPrefs = mutableListOf<PreferenceMetadata>()
                        hierarchy.forEachRecursively { node ->
                            if (node !is PreferenceHierarchy) {
                                val meta = node.metadata
                                // Subscreen navigation entry points are screens, not leaf
                                // preferences
                                if (meta !is PreferenceScreenMetadata) {
                                    collectedPrefs.add(meta)
                                }
                            }
                        }

                        for (pref in collectedPrefs) {
                            val tags =
                                try {
                                    pref.tags(context)
                                } catch (e: Throwable) {
                                    emptyArray()
                                }
                            val isUiOnly =
                                tags.contains(UI_ONLY_PREFERENCE) ||
                                    tags.contains(METADATA_IN_UI) ||
                                    pref.javaClass.simpleName.contains("IntroPreference") ||
                                    pref.javaClass.simpleName.contains("FooterPreference") ||
                                    pref.javaClass.simpleName.contains("BannerPreference") ||
                                    pref.javaClass.simpleName.contains("IllustrationPreference") ||
                                    pref.javaClass.simpleName.contains("DividerPreference") ||
                                    pref.javaClass.simpleName.contains("SpacerPreference") ||
                                    pref.javaClass.simpleName.contains("HeaderPreference")
                            if (isUiOnly) {
                                continue
                            }

                            val type = resolvePreferenceType(pref)
                            val writable = resolvePreferenceWritable(pref)

                            val prefJson = JSONObject()
                            prefJson.put("preference_key", pref.key)
                            prefJson.put("screen_key", screenKey)
                            prefJson.put("file_name", "${pref.javaClass.simpleName}.kt")
                            prefJson.put("writable", writable)
                            prefJson.put("type", type)
                            preferencesArray.put(prefJson)
                        }
                    } catch (e: Throwable) {
                        println("Error extracting hierarchy for V1 screen $screenKey: ${e.message}")
                    }
                }
            }
        }

        val result = JSONObject()
        result.put("screens", screensArray)
        result.put("preferences", preferencesArray)

        println("START_V1_JSON_PAYLOAD")
        println(result.toString(2))
        println("END_V1_JSON_PAYLOAD")

        try {
            val outFile = File("/tmp/v1_golden_dump.json")
            outFile.writeText(result.toString(2))
        } catch (e: Throwable) {
            // Ignore if /tmp is restricted
        }
    }

    private fun resolvePreferenceType(pref: PreferenceMetadata): String {
        return when {
            pref is BooleanValuePreference -> "boolean"
            pref is IntRangeValuePreference -> "integer"
            pref is FloatValuePreference -> "float"
            pref is LongValuePreference -> "long"
            pref is DiscreteIntValue -> "integer"
            pref is DiscreteStringValue -> "string"
            pref is DiscreteTextValue -> "string"
            pref is DiscreteValue<*> -> "selector"
            pref is PersistentPreference<*> -> {
                val vt = pref.valueType
                when {
                    vt == java.lang.Boolean::class.java || vt == java.lang.Boolean.TYPE -> "boolean"
                    vt == java.lang.Integer::class.java || vt == java.lang.Integer.TYPE -> "integer"
                    vt == java.lang.String::class.java -> "string"
                    vt == java.lang.Float::class.java || vt == java.lang.Float.TYPE -> "float"
                    vt == java.lang.Long::class.java || vt == java.lang.Long.TYPE -> "long"
                    vt.isEnum -> "enum<${vt.simpleName}>"
                    else -> "-"
                }
            }
            pref.javaClass.simpleName.endsWith("SwitchPreference") ||
                pref.javaClass.simpleName.endsWith("TogglePreference") ||
                pref.javaClass.simpleName.endsWith("CheckBoxPreference") ||
                pref.javaClass.simpleName.endsWith("MainSwitchPreference") -> "boolean"
            pref.javaClass.simpleName.endsWith("SeekBarPreference") ||
                pref.javaClass.simpleName.endsWith("SliderPreference") ||
                pref.javaClass.simpleName.contains("TimePicker") -> "integer"
            pref.javaClass.simpleName.endsWith("ListPreference") ||
                pref.javaClass.simpleName.endsWith("DropdownPreference") ||
                pref.javaClass.simpleName.endsWith("RadioPreference") ||
                pref.javaClass.simpleName.endsWith("DialogPreference") ||
                pref.javaClass.simpleName.endsWith("SpinnerPreference") ||
                pref.javaClass.simpleName.contains("Selector") ||
                pref.javaClass.simpleName.contains("NoLimit") ||
                pref.javaClass.simpleName.contains("SetLimit") -> "selector"
            pref.javaClass.simpleName.endsWith("EditTextPreference") ||
                pref.javaClass.simpleName.endsWith("TextPreference") ||
                pref.javaClass.simpleName.contains("AppDetails") -> "string"
            else -> "-"
        }
    }

    private fun resolvePreferenceWritable(pref: PreferenceMetadata): Boolean {
        if (pref is PersistentPreference<*>) {
            return pref.supportsWrite
        }
        return pref.isSetAllowed()
    }
}
