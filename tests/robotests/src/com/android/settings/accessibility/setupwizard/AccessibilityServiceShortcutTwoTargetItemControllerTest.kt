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

package com.android.settings.accessibility.setupwizard

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.android.settings.EmptySetupWizardActivity
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityDialogUtils.DialogEnums.ENABLE_WARNING_FROM_SHORTCUT_TOGGLE
import com.android.settings.accessibility.AccessibilityShortcutsTutorial
import com.android.settings.accessibility.a11yservice.ui.A11yServiceShortcutPreference
import com.android.settings.accessibility.a11yservice.ui.A11yServiceShortcutPreference.Companion.SERVICE_WARNING_DIALOG_REQUEST_CODE
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.setupwizard.items.TwoTargetItem
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment
import com.android.settings.testutils.shadow.ShadowAccessibilityManager
import com.android.settingslib.datastore.KeyValueStore
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper

/** Tests for [AccessibilityServiceShortcutTwoTargetItemController]. */
@RunWith(RobolectricTestRunner::class)
class AccessibilityServiceShortcutTwoTargetItemControllerTest {

    @get:Rule val activityScenarioRule = ActivityScenarioRule(EmptySetupWizardActivity::class.java)

    private val item = TwoTargetItem()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val a11yManager: ShadowAccessibilityManager =
        Shadow.extract(context.getSystemService(AccessibilityManager::class.java))
    private val mockDataStore = mock<KeyValueStore>()

    private lateinit var metadata: A11yServiceShortcutPreference
    private lateinit var serviceInfo: AccessibilityServiceInfo
    private lateinit var controller: AccessibilityServiceShortcutTwoTargetItemController

    @Before
    fun setUp() {
        serviceInfo =
            createMockServiceInfo(
                context,
                ComponentName.unflattenFromString(TEST_COMPONENT_NAME)!!,
                TEST_LABEL,
                UNUSED_SUMMARY,
            )
        a11yManager.setInstalledAccessibilityServiceList(listOf(serviceInfo))
        metadata = A11yServiceShortcutPreference(context, serviceInfo, 0)

        activityScenarioRule.scenario.onActivity { activity ->
            controller =
                AccessibilityServiceShortcutTwoTargetItemController(
                    context,
                    serviceInfo,
                    item,
                    metadata,
                    mockDataStore,
                    activity.supportFragmentManager,
                    activity,
                )
        }
    }

    @After
    fun cleanUp() {
        AccessibilityRepositoryProvider.resetInstanceForTesting()
    }

    @Test
    fun bindData_setsItemPropertiesFromMetadata() {
        controller.bindData(item)
        ShadowLooper.idleMainLooper()

        assertThat(item.title.toString()).contains(TEST_LABEL)
    }

    @Test
    fun initialize_setsOnBindViewListener() {
        controller.initialize()

        assertThat(item.onBindViewListener).isNotNull()
    }

    @Test
    fun onToggleClicked_true_warningRequired_showsWarningDialog() {
        a11yManager.removeAccessibilityServiceWarningExempted(serviceInfo.componentName)

        activityScenarioRule.scenario.onActivity { activity ->
            controller.onToggleClicked(true)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            val fragment =
                activity.supportFragmentManager.findFragmentByTag(
                    AccessibilityServiceWarningDialogFragment::class.simpleName
                )
            assertThat(fragment).isNotNull()
            verify(mockDataStore, never()).setBoolean(any(), any())
        }
    }

    @Test
    fun onToggleClicked_true_warningNotRequired_setsDataStoreAndShowsTutorial() {
        a11yManager.setAccessibilityServiceWarningExempted(serviceInfo.componentName)

        activityScenarioRule.scenario.onActivity { activity ->
            controller.onToggleClicked(true)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            verify(mockDataStore).setBoolean(any(), eq(true))
            val fragment =
                activity.supportFragmentManager.findFragmentByTag(
                    AccessibilityShortcutsTutorial.DialogFragment::class.java.simpleName
                )
            assertThat(fragment).isNotNull()
        }
    }

    @Test
    fun onToggleClicked_false_setsDataStoreToFalse() {
        mockDataStore.stub { on { getBoolean(any()) } doReturn true }

        controller.onToggleClicked(false)

        verify(mockDataStore).setBoolean(any(), eq(false))
    }

    @Test
    fun onToggleClicked_sameValue_doesNothing() {
        mockDataStore.stub { on { getBoolean(any()) } doReturn true }

        controller.onToggleClicked(true)

        verify(mockDataStore, never()).setBoolean(any(), any())
    }

    @Test
    fun dialogResult_allow_updatesDataStoreAndShowsTutorial() {
        val result =
            Bundle().apply {
                putString(
                    AccessibilityServiceWarningDialogFragment.RESULT_STATUS,
                    AccessibilityServiceWarningDialogFragment.RESULT_STATUS_ALLOW,
                )
                putInt(
                    AccessibilityServiceWarningDialogFragment.RESULT_DIALOG_CONTEXT,
                    ENABLE_WARNING_FROM_SHORTCUT_TOGGLE,
                )
            }

        activityScenarioRule.scenario.onActivity { activity ->
            controller.initialize()
            activity.supportFragmentManager.setFragmentResult(
                SERVICE_WARNING_DIALOG_REQUEST_CODE,
                result,
            )
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            verify(mockDataStore).setBoolean(any(), eq(true))
            val fragment =
                activity.supportFragmentManager.findFragmentByTag(
                    AccessibilityShortcutsTutorial.DialogFragment::class.java.simpleName
                )
            assertThat(fragment).isNotNull()
        }
    }

    @Test
    fun dialogResult_deny_nothingHappens() {
        val result =
            Bundle().apply {
                putString(
                    AccessibilityServiceWarningDialogFragment.RESULT_STATUS,
                    AccessibilityServiceWarningDialogFragment.RESULT_STATUS_DENY,
                )
                putInt(
                    AccessibilityServiceWarningDialogFragment.RESULT_DIALOG_CONTEXT,
                    ENABLE_WARNING_FROM_SHORTCUT_TOGGLE,
                )
            }

        activityScenarioRule.scenario.onActivity { activity ->
            controller.initialize()
            activity.supportFragmentManager.setFragmentResult(
                SERVICE_WARNING_DIALOG_REQUEST_CODE,
                result,
            )
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            verify(mockDataStore, never()).setBoolean(any(), any())
        }
    }

    @Test
    fun switchAccessibilityClick_warningRequired_showsWarningDialog() {
        a11yManager.removeAccessibilityServiceWarningExempted(serviceInfo.componentName)
        controller.initialize()

        activityScenarioRule.scenario.onActivity { activity ->
            val rootView = LayoutInflater.from(activity).inflate(item.layoutResource, null)
            val switchView = rootView.findViewById<View>(R.id.sud_items_switch)

            item.onBindView(rootView)

            switchView.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            val fragment =
                activity.supportFragmentManager.findFragmentByTag(
                    AccessibilityServiceWarningDialogFragment::class.simpleName
                )
            assertThat(fragment).isNotNull()
        }
    }

    companion object {
        private const val TEST_COMPONENT_NAME = "com.test/.Service"
        private const val TEST_LABEL = "Test Service"
        private const val UNUSED_SUMMARY = "unused"
    }
}
