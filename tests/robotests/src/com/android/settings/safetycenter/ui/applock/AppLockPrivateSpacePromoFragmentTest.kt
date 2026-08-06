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

package com.android.settings.safetycenter.ui.applock

import android.app.Application
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_COLLAPSE
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_DISMISS
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_EXPAND
import androidx.fragment.app.testing.launchFragment
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasPackage
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.android.settings.R
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowUtils
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestParameterInjector::class)
@Config(shadows = [ShadowUtils::class, SettingsShadowResources::class])
class AppLockPrivateSpacePromoFragmentTest {

    @get:Rule val intentsRule = IntentsRule()

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        AppLockTestHelper.setPrivateSpaceSupported(application, true)
    }

    private fun runTest(testBlock: (AppLockPrivateSpacePromoFragment) -> Unit) {
        val scenario =
            launchFragment<AppLockPrivateSpacePromoFragment>(themeResId = R.style.Theme_Settings)
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            testBlock(fragment)
        }
        scenario.close()
    }

    @Test
    fun launchFragment_showsDialog() {
        runTest {
            onView(withId(R.id.bottom_sheet)).inRoot(isDialog()).check(matches(isDisplayed()))
        }
    }

    @Test
    fun launchFragment_showsCorrectContent() {
        runTest {
            onView(withId(R.id.title))
                .inRoot(isDialog())
                .check(matches(withText(R.string.app_lock_private_space_promo_title)))

            onView(withId(R.id.summary_title))
                .inRoot(isDialog())
                .check(matches(withText(R.string.app_lock_private_space_dialog_card_title)))

            onView(withId(R.id.summary))
                .inRoot(isDialog())
                .check(matches(withText(R.string.app_lock_private_space_dialog_card_body)))

            onView(withId(R.id.dismiss_button))
                .inRoot(isDialog())
                .check(matches(withText(R.string.app_lock_private_space_dialog_dismiss_button)))

            onView(withId(R.id.settings_text_button))
                .inRoot(isDialog())
                .check(
                    matches(withText(R.string.app_lock_private_space_dialog_settings_text_button))
                )
        }
    }

    @Test
    fun launchFragment_dismissButtonClick_dismissesDialog() {
        runTest {
            onView(withId(R.id.dismiss_button)).inRoot(isDialog()).perform(scrollTo(), click())
            ShadowLooper.idleMainLooper()

            onView(withId(R.id.bottom_sheet)).check(doesNotExist())
        }
    }

    @Test
    fun launchFragment_settingsTextButtonClick_launchesPrivateSpaceSettingsAndDismisses() {
        runTest {
            onView(withId(R.id.settings_text_button))
                .inRoot(isDialog())
                .perform(scrollTo(), click())
            ShadowLooper.idleMainLooper()

            // Verify Intent
            intended(hasAction(AppLockPrivateSpacePromoFragment.ACTION_OPEN_PRIVATE_SPACE_SETTINGS))
            intended(hasPackage(application.packageName))

            // Verify Dismiss
            onView(withId(R.id.bottom_sheet)).check(doesNotExist())
        }
    }

    @Test
    fun launchFragment_settingsTextButtonClick_whenActivityNotFound_dismissedAndShowsToast() {
        // Enable strict activity checking to force ActivityNotFoundException in Robolectric
        shadowOf(application).checkActivities(true)
        AppLockTestHelper.setPrivateSpaceSupported(application, false)

        runTest {
            onView(withId(R.id.settings_text_button))
                .inRoot(isDialog())
                .perform(scrollTo(), click())
            ShadowLooper.idleMainLooper()

            // Verify Toast
            val latestToast = ShadowToast.getLatestToast()
            assertThat(latestToast).isNotNull()
            assertThat(ShadowToast.getTextOfLatestToast())
                .isEqualTo(application.getString(R.string.disabled_feature))

            // Verify Dismiss
            onView(withId(R.id.bottom_sheet)).check(doesNotExist())
        }

        // Reset checkActivities to default (false)
        shadowOf(application).checkActivities(false)
    }

    @Test
    fun launchFragment_suppressesContainerAccessibilityActions() {
        runTest { fragment ->
            val dialog = fragment.dialog
            assertNotNull(dialog)

            val bottomSheet =
                dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            assertNotNull(bottomSheet)

            assertThat(bottomSheet.importantForAccessibility)
                .isEqualTo(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
            assertThat(bottomSheet.isFocusable).isFalse()
            assertThat(bottomSheet.isClickable).isFalse()

            val info = AccessibilityNodeInfoCompat.obtain()
            try {
                bottomSheet.onInitializeAccessibilityNodeInfo(info.unwrap())

                val hasActionDismiss = info.actionList.any { it.id == ACTION_DISMISS.id }
                assertThat(hasActionDismiss).isFalse()

                val hasActionExpand = info.actionList.any { it.id == ACTION_EXPAND.id }
                assertThat(hasActionExpand).isFalse()

                val hasActionCollapse = info.actionList.any { it.id == ACTION_COLLAPSE.id }
                assertThat(hasActionCollapse).isFalse()
            } finally {
                info.recycle()
            }
        }
    }

    @Test
    fun isSupported_activityExists_returnsTrue() {
        AppLockTestHelper.setPrivateSpaceSupported(application, true)
        assertThat(AppLockPrivateSpacePromoFragment.isSupported(application)).isTrue()
    }

    @Test
    fun isSupported_activityDoesNotExist_returnsFalse() {
        AppLockTestHelper.setPrivateSpaceSupported(application, false)
        assertThat(AppLockPrivateSpacePromoFragment.isSupported(application)).isFalse()
    }
}
