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

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.Flags
import com.android.settings.accessibility.data.AccessibilityRepository
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.setupwizard.data.ServiceData
import com.android.settings.accessibility.setupwizard.data.ServiceDataBuilder
import com.android.settings.testutils.SystemProperty
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal
import com.google.android.setupdesign.GlifRecyclerLayout
import com.google.android.setupdesign.items.Item
import com.google.android.setupdesign.items.RecyclerItemAdapter
import com.google.android.setupdesign.items.SwitchItem
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests for [AccessibilitySetupWizardFragment]. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class, ShadowRestrictedLockUtilsInternal::class])
class AccessibilitySetupWizardFragmentTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val testDispatcher = UnconfinedTestDispatcher()

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val mockRepository: AccessibilityRepository = mock()
    private val mockBuilder: ServiceDataBuilder = mock()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        AccessibilityRepositoryProvider.resetInstanceForTesting()
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_defaultAccessibilityService,
            TEST_SCREEN_READER,
        )
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_defaultSelectToSpeakService,
            TEST_SELECT_TO_SPEAK,
        )
        mockRepository.stub {
            on { getAccessibilityServiceInfoFlow(any()) } doReturn MutableStateFlow(null)
        }
        mockBuilder.stub { onBlocking { build(null) } doReturn ServiceData(isVisible = false) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        AccessibilityRepositoryProvider.resetInstanceForTesting()
    }

    @Test
    fun onViewCreated_hasCorrectTitleAndDescription() {
        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val layout =
                    fragment
                        .requireView()
                        .findViewById<GlifRecyclerLayout>(R.id.accessibility_suw_screen_layout)

                val headerText = layout.headerTextView.text
                assertThat(headerText)
                    .isEqualTo(appContext.getString(R.string.vision_settings_title))
                val descriptionText = layout.descriptionTextView.text
                assertThat(descriptionText)
                    .isEqualTo(appContext.getString(R.string.vision_settings_description))
            }
        }
    }

    @Test
    fun onViewCreated_servicesInstalled_showsItemsWithCorrectTitles() {
        val screenReaderComponent = ComponentName.unflattenFromString(TEST_SCREEN_READER)!!
        val talkBackInfo = mock<AccessibilityServiceInfo>()
        val expectedData = ServiceData(isVisible = true, title = TEST_SCREEN_READER_LABEL)
        val serviceFlow = MutableStateFlow<AccessibilityServiceInfo?>(talkBackInfo)
        mockRepository.stub {
            on { getAccessibilityServiceInfoFlow(screenReaderComponent) } doReturn serviceFlow
        }
        mockBuilder.stub { onBlocking { build(talkBackInfo) } doReturn expectedData }

        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val screenReaderItem = findItem(fragment, R.id.screen_reader_in_suw)
                assertThat(screenReaderItem).isNotNull()
                assertThat(screenReaderItem?.isVisible).isTrue()
                assertThat(screenReaderItem?.title.toString()).isEqualTo(TEST_SCREEN_READER_LABEL)
            }
        }
    }

    @Test
    fun onViewCreated_noServicesInstalled_hidesItems() {
        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val screenReaderItem = findItem(fragment, R.id.screen_reader_in_suw)
                assertThat(screenReaderItem?.isVisible).isFalse()

                val selectToSpeakItem = findItem(fragment, R.id.select_to_speak_in_suw)
                assertThat(selectToSpeakItem?.isVisible).isFalse()
            }
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onViewCreated_removeAnimationsConfigEnabled_showsRemoveAnimationsItem() {
        SettingsShadowResources.overrideResource(
            R.bool.config_allow_remove_animations_in_setup_wizard,
            true,
        )

        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val item = findItem(fragment, R.id.remove_animations_in_suw) as? SwitchItem

                assertThat(item).isNotNull()
                assertThat(item?.isVisible).isTrue()
            }
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ALLOW_REMOVE_ANIMATIONS_IN_SETUP_WIZARD)
    fun onViewCreated_removeAnimationsConfigDisabled_hidesRemoveAnimationsItem() {
        SettingsShadowResources.overrideResource(
            R.bool.config_allow_remove_animations_in_setup_wizard,
            false,
        )

        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val item = findItem(fragment, R.id.remove_animations_in_suw) as? SwitchItem

                assertThat(item).isNotNull()
                assertThat(item?.isVisible).isFalse()
            }
        }
    }

    @Test
    fun onViewCreated_itemAnimator_isNull() {
        launchFragment().use { scenario ->
            scenario.onFragment { fragment ->
                val layout =
                    fragment
                        .requireView()
                        .findViewById<GlifRecyclerLayout>(R.id.accessibility_suw_screen_layout)

                assertThat(layout.recyclerView.itemAnimator).isNull()
            }
        }
    }

    private val viewModelFactory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AccessibilitySetupWizardViewModel(
                    appContext as Application,
                    mockRepository,
                    mockBuilder,
                )
                    as T
            }
        }

    private fun launchFragment(
        factory: ViewModelProvider.Factory = viewModelFactory
    ): FragmentScenario<AccessibilitySetupWizardFragment> =
        launchFragmentInContainer<AccessibilitySetupWizardFragment>(
            themeResId = R.style.GlifTheme
        ) {
            AccessibilitySetupWizardFragment().apply { this.testFactory = factory }
        }

    private fun findItem(fragment: AccessibilitySetupWizardFragment, targetId: Int): Item? {
        val layout =
            fragment
                .requireView()
                .findViewById<GlifRecyclerLayout>(R.id.accessibility_suw_screen_layout)
        val adapter = layout.adapter as RecyclerItemAdapter
        return adapter.findItemById(targetId).getItemAt(0) as? Item
    }

    companion object {
        private const val TEST_SCREEN_READER = "com.test.talkback/.TalkBackService"
        private const val TEST_SCREEN_READER_LABEL = "TalkBack"
        private const val TEST_SELECT_TO_SPEAK = "com.test.talkback/.SelectToSpeakService"
        private const val TEST_SELECT_TO_SPEAK_LABEL = "Select to Speak"

        private var systemProperty: SystemProperty? = null

        @BeforeClass
        @JvmStatic
        fun setup() {
            // Robolectric by default creates Activity contexts without an associated Display.
            // This property ensures the Activity context is attached to a simulated display,
            // preventing UnsupportedOperationException when code calls Context#getDisplay().
            systemProperty =
                SystemProperty().apply { override("robolectric.createActivityContexts", "true") }
        }

        @AfterClass
        @JvmStatic
        fun cleanUp() {
            systemProperty?.let {
                it.close()
                systemProperty = null
            }
        }
    }
}
