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

package com.android.settings.accessibility.setupwizard

import android.content.ComponentName
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.android.settings.EmptySetupWizardActivity
import com.android.settings.R
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.setupwizard.data.ServiceData
import com.android.settings.accessibility.setupwizard.items.RestrictedItem
import com.android.settings.testutils.shadow.ShadowAccessibilityManager
import com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper

/** Tests for [AccessibilityServiceItemController]. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowRestrictedLockUtilsInternal::class])
class AccessibilityServiceItemControllerTest {

    @get:Rule val activityScenarioRule = ActivityScenarioRule(EmptySetupWizardActivity::class.java)

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val item = RestrictedItem(appContext, null)
    private val serviceDataFlow = MutableStateFlow<ServiceData?>(null)
    private val controller: AccessibilityServiceItemController =
        object :
            AccessibilityServiceItemController(
                appContext,
                item,
                TEST_COMPONENT_NAME,
                serviceDataFlow,
            ) {}

    @After
    fun cleanUp() {
        AccessibilityRepositoryProvider.resetInstanceForTesting()
        ShadowRestrictedLockUtilsInternal.reset()
    }

    @Test
    fun bindData_serviceInstalled_setsTitleAndIcon() {
        controller.bindData(item)
        serviceDataFlow.value = ServiceData(isVisible = true, title = TEST_LABEL, iconBitmap = null)
        ShadowLooper.idleMainLooper()

        assertThat(item.title.toString()).isEqualTo(TEST_LABEL)
        assertThat(item.isVisible).isTrue()
    }

    @Test
    fun bindData_noServicesInstalled_hidesItems() {
        controller.bindData(item)
        serviceDataFlow.value = ServiceData(isVisible = false)
        ShadowLooper.idleMainLooper()

        assertThat(item.isVisible).isFalse()
    }

    @Test
    fun onStart_restrictedByAdmin_itemIsDisabled() {
        ShadowRestrictedLockUtilsInternal.setAccessibilityServiceRestricted(true)

        controller.onStart()

        assertThat(item.isRestricted).isTrue()
        assertThat(item.isEnabled).isFalse()
    }

    @Test
    fun onStart_restrictedByEcm_itemIsDisabled() {
        ShadowRestrictedLockUtilsInternal.setEcmRestrictedPkgs("com.test")

        controller.onStart()

        assertThat(item.isRestricted).isTrue()
        assertThat(item.isEnabled).isFalse()
    }

    @Test
    fun onItemSelected_navigatesToAccessibilityServiceSetupWizardFragmentWithCorrectArgs() {
        val testComponentName = ComponentName.unflattenFromString(TEST_COMPONENT_NAME)!!
        val serviceInfo =
            createMockServiceInfo(appContext, testComponentName, TEST_LABEL, TEST_SUMMARY)
        val a11yManager: ShadowAccessibilityManager =
            Shadow.extract(appContext.getSystemService(AccessibilityManager::class.java))
        a11yManager.setInstalledAccessibilityServiceList(listOf(serviceInfo))
        item.summary = TEST_SUMMARY
        controller.bindData(item)
        ShadowLooper.idleMainLooper()
        activityScenarioRule.scenario.onActivity { activity ->
            activity.setContentView(R.layout.accessibility_suw_activity)

            controller.onItemSelected(activity)
            activity.supportFragmentManager.executePendingTransactions()

            val currentFragment =
                activity.supportFragmentManager.findFragmentById(R.id.fragment_container)
            assertThat(currentFragment)
                .isInstanceOf(AccessibilityServiceSetupWizardFragment::class.java)
            val args = currentFragment?.arguments
            assertThat(
                    args?.getParcelable(
                        AccessibilityServiceSetupWizardFragment.ARG_COMPONENT_NAME,
                        ComponentName::class.java,
                    )
                )
                .isEqualTo(testComponentName)
            assertThat(args?.getString(AccessibilityServiceSetupWizardFragment.ARG_DESCRIPTION))
                .isEqualTo(TEST_SUMMARY)
            assertThat(args?.getInt(AccessibilityServiceSetupWizardFragment.ARG_METRICS_CATEGORY))
                .isEqualTo(controller.metricsCategory)
        }
    }

    companion object {
        private const val TEST_COMPONENT_NAME = "com.test/.Service"
        private const val TEST_LABEL = "Test Service"
        private const val TEST_SUMMARY = "This is a test summary description."
    }
}
