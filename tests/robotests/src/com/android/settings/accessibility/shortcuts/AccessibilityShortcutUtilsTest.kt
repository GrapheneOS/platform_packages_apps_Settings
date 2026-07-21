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

package com.android.settings.accessibility.shortcuts

import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityShortcutInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.icu.text.ListFormatter
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import com.android.internal.accessibility.AccessibilityShortcutController.COLOR_FILTER_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.COLOR_INVERSION_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_COMPONENT_NAME
import com.android.settings.R
import com.android.settings.accessibility.data.AccessibilityRepository
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.testutils.AccessibilityTestUtils
import com.android.settings.testutils.shadow.ShadowAccessibilityManager
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow

/** Tests for [AccessibilityShortcutUtils]. */
@RunWith(RobolectricTestRunner::class)
class AccessibilityShortcutUtilsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val a11yManager: ShadowAccessibilityManager =
        Shadow.extract(context.getSystemService(AccessibilityManager::class.java))
    private val accessibilityRepository: AccessibilityRepository = mock()

    @Before
    fun setUp() {
        val mockInfo = createA11yActivity()
        val serviceInfo = createA11yServiceInfo()
        a11yManager.run {
            setInstalledAccessibilityShortcutListAsUser(listOf(mockInfo))
            setInstalledAccessibilityServiceList(listOf(serviceInfo))
        }
        accessibilityRepository.stub {
            on { getAccessibilityServiceInfo(any()) } doReturn null
            on { getAccessibilityServiceInfo(A11Y_SERVICE_COMPONENT) } doReturn serviceInfo
            on { getAccessibilityShortcutInfo(any()) } doReturn null
            on { getAccessibilityShortcutInfo(A11Y_ACTIVITY_COMPONENT) } doReturn mockInfo
        }
    }

    @After
    fun cleanUp() {
        AccessibilityRepositoryProvider.resetInstanceForTesting()
    }

    @Test
    fun getTitlesForShortcutTargets_magnificationFeature_returnsSpecificTitle() {
        val feature = MAGNIFICATION_COMPONENT_NAME.flattenToString()
        val expectedTitle =
            context.getString(R.string.accessibility_screen_magnification_shortcut_title)

        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(feature))

        assertThat(result.first).isEqualTo(expectedTitle)
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_multipleTargetsIncludingMagnification_returnsCorrectSubtitle() {
        val feature1 = MAGNIFICATION_COMPONENT_NAME.flattenToString()
        val expectedLabel1 = context.getString(R.string.accessibility_screen_magnification_title)

        val feature2 = COLOR_INVERSION_COMPONENT_NAME.flattenToString()
        val expectedLabel2 =
            context.getString(R.string.accessibility_display_inversion_preference_title)

        val result =
            AccessibilityShortcutUtils.getTitlesForShortcutTargets(
                context,
                setOf(feature1, feature2),
            )

        val expectedSubtitle =
            context.getString(
                R.string.accessibility_shortcut_edit_screen_prompt,
                ListFormatter.getInstance().format(listOf(expectedLabel1, expectedLabel2)),
            )
        assertThat(result.first)
            .isEqualTo(context.getString(R.string.accessibility_shortcut_edit_screen_title))
        assertThat(result.second).isEqualTo(expectedSubtitle)
    }

    @Test
    fun getTitlesForShortcutTargets_frameworkFeature_returnsCorrectTitle() {
        val feature = COLOR_INVERSION_COMPONENT_NAME.flattenToString()
        val expectedTitle =
            context.getString(R.string.accessibility_display_inversion_shortcut_title)

        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(feature))

        assertThat(result.first).isEqualTo(expectedTitle)
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_colorFilterFeature_returnsCorrectTitle() {
        val feature = COLOR_FILTER_COMPONENT_NAME.flattenToString()
        val expectedTitle = context.getString(R.string.accessibility_color_filter_shortcut_title)

        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(feature))

        assertThat(result.first).isEqualTo(expectedTitle)
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_daltonizerFeature_returnsSpecificTitle() {
        val feature = DALTONIZER_COMPONENT_NAME.flattenToString()
        val expectedTitle = context.getString(R.string.accessibility_daltonizer_shortcut_title)

        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(feature))

        assertThat(result.first).isEqualTo(expectedTitle)
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_a11yServiceFeature_returnCorrectTitle() {
        val feature = A11Y_SERVICE_COMPONENT.flattenToString()
        val expectedLabel = A11Y_SERVICE_COMPONENT.shortClassName

        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(feature))

        assertThat(result.first)
            .isEqualTo(context.getString(R.string.accessibility_shortcut_title, expectedLabel))
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_a11yActivityFeature_returnCorrectTitle() {
        val feature = A11Y_ACTIVITY_COMPONENT.flattenToString()
        val expectedLabel = DEFAULT_LABEL

        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(feature))

        assertThat(result.first)
            .isEqualTo(context.getString(R.string.accessibility_shortcut_title, expectedLabel))
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_multipleTargets_returnsCorrectTitleAndSubtitle() {
        val feature1 = COLOR_INVERSION_COMPONENT_NAME.flattenToString()
        val expectedLabel1 =
            context.getString(R.string.accessibility_display_inversion_preference_title)

        val feature2 = A11Y_SERVICE_COMPONENT.flattenToString()
        val expectedLabel2 = A11Y_SERVICE_COMPONENT.shortClassName

        val result =
            AccessibilityShortcutUtils.getTitlesForShortcutTargets(
                context,
                setOf(feature1, feature2),
            )

        val expectedSubtitle =
            context.getString(
                R.string.accessibility_shortcut_edit_screen_prompt,
                ListFormatter.getInstance().format(listOf(expectedLabel1, expectedLabel2)),
            )
        assertThat(result.first)
            .isEqualTo(context.getString(R.string.accessibility_shortcut_edit_screen_title))
        assertThat(result.second).isEqualTo(expectedSubtitle)
    }

    @Test
    fun getTitlesForShortcutTargets_noLabels_returnsGenericTitle() {
        val result = AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, emptySet())

        assertThat(result.first)
            .isEqualTo(context.getString(R.string.accessibility_shortcut_edit_screen_title))
        assertThat(result.second).isNull()
    }

    @Test
    fun getTitlesForShortcutTargets_targetMissingLabel_returnsIdAsFallback() {
        val targetId = "target1"
        val result =
            AccessibilityShortcutUtils.getTitlesForShortcutTargets(context, setOf(targetId))

        assertThat(result.first)
            .isEqualTo(context.getString(R.string.accessibility_shortcut_title, targetId))
        assertThat(result.second).isNull()
    }

    private fun createA11yServiceInfo(): AccessibilityServiceInfo {
        return AccessibilityTestUtils.createAccessibilityServiceInfo(
                context,
                A11Y_SERVICE_COMPONENT,
                false,
            )
            .apply { isAccessibilityTool = true }
    }

    private fun createA11yActivity(): AccessibilityShortcutInfo {
        val mockActivityInfo =
            mock<ActivityInfo>().apply {
                packageName = PACKAGE_NAME
                name = A11Y_ACTIVITY_COMPONENT.className
                applicationInfo = ApplicationInfo()
            }
        mockActivityInfo.stub { on { loadLabel(any()) } doReturn DEFAULT_LABEL }

        val mockInfo = mock<AccessibilityShortcutInfo>()
        mockInfo.stub {
            on { getComponentName() } doReturn A11Y_ACTIVITY_COMPONENT
            on { getActivityInfo() } doReturn mockActivityInfo
        }
        return mockInfo
    }

    companion object {
        private const val PACKAGE_NAME = "com.foo.bar"
        private val A11Y_SERVICE_COMPONENT = ComponentName(PACKAGE_NAME, "FakeA11yService")
        private val A11Y_ACTIVITY_COMPONENT = ComponentName(PACKAGE_NAME, "FakeA11yActivity")

        private const val DEFAULT_LABEL = "default label"
    }
}
