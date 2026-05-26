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

package com.android.settings.tests.screenshot.dream

import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.settings.dream.DreamSettings
import com.android.settingslib.dream.DreamBackend
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import platform.test.screenshot.DeviceEmulationSpec
import platform.test.screenshot.DisplaySpec
import platform.test.screenshot.FragmentScreenshotTestRule
import platform.test.screenshot.ViewScreenshotTestRule.Mode
import platform.test.screenshot.matchers.PixelPerfectMatcher

@RunWith(AndroidJUnit4::class)
class ScreensaverScreenRtlScreenshotTest {
    companion object {
        private val Phone =
            DisplaySpec("phone", naturalWidth = 1080, naturalHeight = 2340, densityDpi = 420)
    }

    private val setFlagsRule = SetFlagsRule()
    private val fragmentScreenshotTestRule =
        FragmentScreenshotTestRule(
            DeviceEmulationSpec(Phone, locale = Locale.forLanguageTag("ar-EG")),
            DreamsGoldenPathManager(InstrumentationRegistry.getInstrumentation().context),
            PixelPerfectMatcher(),
            true,
        )

    @Rule
    @JvmField
    val ruleChain = RuleChain.outerRule(setFlagsRule).around(fragmentScreenshotTestRule)

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        updateDreamBackend(FakeDreamBackend(context))
    }

    @After
    fun tearDown() {
        updateDreamBackend(null)
    }

    @Test
    @EnableFlags(android.service.dreams.Flags.FLAG_DREAMS_SWITCHER)
    fun testScreensaverScreen_rtl() {
        fragmentScreenshotTestRule.screenshotTest(
            "screensaver_screen_rtl",
            Mode.MatchSize,
            DreamSettings(),
        )
    }

    private fun updateDreamBackend(backend: DreamBackend?) {
        val backendField = DreamBackend::class.java.getDeclaredField("sInstance")
        backendField.isAccessible = true
        backendField.set(null, backend)
    }
}
