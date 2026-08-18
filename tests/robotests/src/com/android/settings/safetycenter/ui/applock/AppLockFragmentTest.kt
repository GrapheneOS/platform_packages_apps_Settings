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

import android.app.Activity
import android.app.ActivityClient
import android.app.ActivityManager.TaskDescription
import android.app.Application
import android.app.IActivityClientController
import android.app.KeyguardManager
import android.app.settings.SettingsEnums
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricEnrollmentStatus
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.security.applock.AppLockManager
import android.text.Spannable
import android.text.style.BulletSpan
import android.view.View
import androidx.core.net.toUri
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.Lifecycle
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasData
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.android.internal.widget.LockPatternUtils
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.TestUtils
import com.android.settings.biometrics.BiometricEnrollActivity
import com.android.settings.password.ChooseLockGeneric.ChooseLockGenericFragment
import com.android.settings.spa.applock.AppLockAuthTracker
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowAppLockAuthHelper
import com.android.settings.testutils.shadow.ShadowApplicationPackageManager
import com.android.settings.testutils.shadow.ShadowUtils
import com.android.settingslib.Utils.getColorAttrDefaultColor
import com.android.settingslib.applications.ApplicationsState
import com.android.settingslib.core.AbstractPreferenceController
import com.android.settingslib.widget.BannerMessagePreference
import com.android.settingslib.widget.ButtonPreference
import com.android.settingslib.widget.FooterPreference
import com.android.settingslib.widget.TopIntroPreference
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameter
import kotlin.test.assertNotNull
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowKeyguardManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestParameterInjector::class)
@Config(
    shadows =
        [
            ShadowUtils::class,
            SettingsShadowResources::class,
            ShadowKeyguardManager::class,
            ShadowAppLockAuthHelper::class,
            ShadowApplicationPackageManager::class,
        ]
)
class AppLockFragmentTest {
    @get:Rule val setFlagsRule = SetFlagsRule()
    @get:Rule val intentsRule = IntentsRule()

    @Mock private lateinit var biometricManager: BiometricManager
    @Mock private lateinit var lockPatternUtils: LockPatternUtils

    private lateinit var application: Application
    private lateinit var closeable: AutoCloseable
    private lateinit var shadowKeyguardManager: ShadowKeyguardManager
    private lateinit var mockAppLockManager: AppLockManager

    @Before
    fun setUp() {
        val mockApplicationsState = mock(ApplicationsState::class.java)
        val mockSession = mock(ApplicationsState.Session::class.java)
        whenever(mockApplicationsState.newSession(any(), any())).thenAnswer { invocation ->
            val callbacks = invocation.getArgument<ApplicationsState.Callbacks>(0)
            whenever(mockSession.rebuild(any(), any(), anyBoolean())).thenAnswer {
                callbacks.onRebuildComplete(ArrayList())
                null
            }
            Handler(Looper.getMainLooper()).post { callbacks.onLoadEntriesCompleted() }
            mockSession
        }
        ReflectionHelpers.setStaticField(
            ApplicationsState::class.java,
            /* fieldName= */ "sInstance",
            mockApplicationsState,
        )

        ShadowUtils.reset()
        closeable = MockitoAnnotations.openMocks(this)
        application = ApplicationProvider.getApplicationContext()

        // TODO(b/507668866): Update with ShadowBiometricManager with getEnrollmentStatus
        // implemented
        shadowOf(application).setSystemService(Context.BIOMETRIC_SERVICE, biometricManager)
        whenever(biometricManager.enrollmentStatus).thenReturn(
            mapOf(
                BiometricManager.TYPE_FINGERPRINT to BiometricEnrollmentStatus(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0),
                BiometricManager.TYPE_FACE to BiometricEnrollmentStatus(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0),
            ))

        // TODO(b/507668866): Create a proper ShadowAppLockManager instead of manually
        //  mocking it here.
        mockAppLockManager = mock(AppLockManager::class.java)
        shadowOf(application).setSystemService(Context.APP_LOCK_SERVICE, mockAppLockManager)
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(true)
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(true)

        val keyguardManager = application.getSystemService(KeyguardManager::class.java)!!
        shadowKeyguardManager = shadowOf(keyguardManager)
        ShadowAppLockAuthHelper.reset()
        AppLockAuthTracker.resetForTesting()

        val featureFactory = FakeFeatureFactory.setupForTest()
        whenever(featureFactory.securityFeatureProvider.getLockPatternUtils(any()))
            .thenReturn(lockPatternUtils)

        whenever(lockPatternUtils.getCredentialTypeForUser(anyInt()))
            .thenReturn(LockPatternUtils.CREDENTIAL_TYPE_PIN)
        AppLockTestHelper.setPrivateSpaceSupported(application, true)
    }

    @After
    fun tearDown() {
        ReflectionHelpers.setStaticField(
            ApplicationsState::class.java,
            /* fieldName= */ "sInstance",
            null,
        )
        ShadowUtils.reset()
        ShadowAppLockAuthHelper.reset()
        AppLockAuthTracker.resetForTesting()
        ActivityClient.setActivityClientController(null)
        closeable.close()
    }

    private fun runTest(args: Bundle? = null, testBlock: (AppLockFragment) -> Unit) {
        val scenario =
            launchFragmentInContainer<AppLockFragment>(
                fragmentArgs = args,
                themeResId = R.style.Theme_Settings,
            )
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            testBlock(fragment)
        }
        scenario.close()
    }

    private fun runTestPreAuthed(testBlock: (AppLockFragment) -> Unit) {
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }
        runTest(args, testBlock)
    }

    private fun launchFragmentPreAuthed(): FragmentScenario<AppLockFragment> {
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }
        return launchFragmentInContainer<AppLockFragment>(
            fragmentArgs = args,
            themeResId = R.style.Theme_Settings,
        )
    }

    private fun triggerAuthenticationSuccess() {
        assertThat(ShadowAppLockAuthHelper.showPromptCalled).isTrue()
        val mockResult = org.mockito.Mockito.mock(BiometricPrompt.AuthenticationResult::class.java)
        ShadowAppLockAuthHelper.lastCallback!!.onAuthenticationSucceeded(mockResult)
        ShadowLooper.idleMainLooper()
    }

    private fun <T : AbstractPreferenceController> AppLockFragment.use(clazz: Class<T>): T {
        return ReflectionHelpers.callInstanceMethod<T>(
            this,
            "use",
            ReflectionHelpers.ClassParameter.from(Class::class.java, clazz),
        )
    }

    @Test
    fun getMetricsCategory_returnsAppLockSettings() {
        val fragment = AppLockFragment()
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.APP_LOCK_SETTINGS)
    }

    @Test
    fun onStart_configuresRecentsPrivacy() {
        val mockController = mock(IActivityClientController::class.java)
        ActivityClient.setActivityClientController(mockController)

        val scenario =
            launchFragmentInContainer<AppLockFragment>(themeResId = R.style.Theme_Settings)
        scenario.moveToState(Lifecycle.State.STARTED)

        var expectedBgColor = 0
        scenario.onFragment { fragment ->
            expectedBgColor =
                getColorAttrDefaultColor(fragment.requireContext(), android.R.attr.colorBackground)
        }

        val captor = ArgumentCaptor.forClass(TaskDescription::class.java)
        verify(mockController, atLeastOnce()).setTaskDescription(any(), captor.capture())

        val customTd = captor.allValues.find { it.backgroundColor == expectedBgColor }
        assertThat(customTd).isNotNull()
        assertThat(customTd!!.statusBarColor).isEqualTo(expectedBgColor)
        scenario.close()
    }

    @Test
    fun onStop_navigatingAway_restoresRecentsPrivacy() {
        val mockController = mock(IActivityClientController::class.java)
        ActivityClient.setActivityClientController(mockController)

        val scenario =
            launchFragmentInContainer<AppLockFragment>(themeResId = R.style.Theme_Settings)
        scenario.moveToState(Lifecycle.State.STARTED)

        // Simulate stopping (navigating away, not rotation)
        scenario.moveToState(Lifecycle.State.CREATED)

        val captor = ArgumentCaptor.forClass(TaskDescription::class.java)
        verify(mockController, atLeastOnce()).setTaskDescription(any(), captor.capture())
        val restoredTd = captor.allValues.last()
        assertThat(restoredTd).isNotNull()
        // Verify TaskDescription statusBarColor is reset to 0/transparent
        // (represented as NEAR_TRANSPARENT_STATUS_BAR_COLOR)
        assertThat(restoredTd.statusBarColor)
            .isEqualTo(AppLockActivityHelper.NEAR_TRANSPARENT_STATUS_BAR_COLOR)
        scenario.close()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun onCreate_marksAppLockSettingsDiscovered() {
        val testUserId = UserHandle.myUserId()
        Settings.Secure.putIntForUser(
            application.contentResolver,
            Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
            Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL,
            testUserId,
        )

        runTest {
            val state =
                Settings.Secure.getIntForUser(
                    application.contentResolver,
                    Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED,
                    Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_INITIAL,
                    testUserId,
                )
            assertThat(state)
                .isEqualTo(Settings.Secure.APP_LOCK_SETTINGS_DISCOVERED_STATE_DISCOVERED)
        }
    }

    @Test
    fun searchIndexProvider_xmlResourcesToIndex_containsSafetyCenterAppLockPage() {
        val resources =
            AppLockFragment.SEARCH_INDEX_DATA_PROVIDER.getXmlResourcesToIndex(
                application,
                /* enabled= */ true,
            )
        assertThat(resources).isNotEmpty()
        assertThat(resources.size).isEqualTo(1)
        assertThat(resources[0].xmlResId).isEqualTo(R.xml.safety_center_app_lock_page)
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun searchIndexProvider_isPageSearchEnabled_whenAvailable_pageIndexIncluded() {
        val indexProvider = AppLockFragment.SEARCH_INDEX_DATA_PROVIDER

        val allXmlKeys = TestUtils.getAllXmlKeys(application, indexProvider)
        val nonIndexableKeys = indexProvider.getNonIndexableKeys(application)
        allXmlKeys.removeAll(nonIndexableKeys)

        assertThat(allXmlKeys).isNotEmpty()
    }

    @Test
    @DisableFlags(android.security.Flags.FLAG_APP_LOCK_APIS)
    fun searchIndexProvider_isPageSearchEnabled_whenFlagsDisabled_pageIndexExcluded() {
        val indexProvider = AppLockFragment.SEARCH_INDEX_DATA_PROVIDER

        val allXmlKeys = TestUtils.getAllXmlKeys(application, indexProvider)
        val nonIndexableKeys = indexProvider.getNonIndexableKeys(application)
        allXmlKeys.removeAll(nonIndexableKeys)

        assertThat(allXmlKeys).isEmpty()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun searchIndexProvider_isPageSearchEnabled_whenUnsupportedDevice_pageIndexExcluded() {
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(false)

        val indexProvider = AppLockFragment.SEARCH_INDEX_DATA_PROVIDER

        val allXmlKeys = TestUtils.getAllXmlKeys(application, indexProvider)
        val nonIndexableKeys = indexProvider.getNonIndexableKeys(application)
        allXmlKeys.removeAll(nonIndexableKeys)

        assertThat(allXmlKeys).isEmpty()
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun searchIndexProvider_isPageSearchEnabled_whenUnsupportedUser_pageIndexExcluded() {
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(false)

        val indexProvider = AppLockFragment.SEARCH_INDEX_DATA_PROVIDER

        val allXmlKeys = TestUtils.getAllXmlKeys(application, indexProvider)
        val nonIndexableKeys = indexProvider.getNonIndexableKeys(application)
        allXmlKeys.removeAll(nonIndexableKeys)

        assertThat(allXmlKeys).isEmpty()
    }

    @Test
    fun onCreatePreferences_authIntroStrings(@TestParameter testCase: AuthIntroTestCase) {
        val enrollmentMap = mutableMapOf<Int, BiometricEnrollmentStatus>()
        if (testCase.fingerprintCount > 0) {
            enrollmentMap[BiometricManager.TYPE_FINGERPRINT] =
                BiometricEnrollmentStatus(testCase.fingerprintStrength, testCase.fingerprintCount)
        }
        if (testCase.faceCount > 0) {
            enrollmentMap[BiometricManager.TYPE_FACE] =
                BiometricEnrollmentStatus(testCase.faceStrength, testCase.faceCount)
        }
        whenever(biometricManager.enrollmentStatus).thenReturn(enrollmentMap)
        whenever(lockPatternUtils.getCredentialTypeForUser(anyInt()))
            .thenReturn(testCase.credentialType)

        runTest { fragment ->
            val introPreference =
                fragment.findPreference<TopIntroPreference>(AppLockFragment.KEY_APP_LOCK_INTRO)
            val expectedTitle = application.getString(testCase.expectedStringResId)
            assertThat(introPreference?.title.toString()).isEqualTo(expectedTitle)
        }
    }

    @Test
    fun onCreatePreferences_helpLinkEmpty_footerHasNoLearnMoreAction() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_appLockHelpLink,
            "",
        )

        runTest {
            val learnMoreText = application.getString(R.string.app_lock_page_main_footer_learn_more)
            onView(withText(learnMoreText)).check(doesNotExist())
        }
    }

    @Test
    fun onCreatePreferences_helpLinkWhitespace_footerHasNoLearnMoreAction() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_appLockHelpLink,
            "   ",
        )

        runTest {
            val learnMoreText = application.getString(R.string.app_lock_page_main_footer_learn_more)
            onView(withText(learnMoreText)).check(doesNotExist())
        }
    }

    @Test
    fun onCreatePreferences_helpLinkNoSchemeResolvable_footerHasLearnMoreAction() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_appLockHelpLink,
            "test.url",
        )
        registerHelpLinkMockResolution("https://test.url")

        runTest {
            val learnMoreText = application.getString(R.string.app_lock_page_main_footer_learn_more)
            onView(withText(learnMoreText)).perform(scrollTo(), click())

            intended(allOf(hasAction(Intent.ACTION_VIEW), hasData("https://test.url".toUri())))
        }
    }

    @Test
    fun onCreatePreferences_helpLinkWithSchemeNotResolvable_footerHasNoLearnMoreAction() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_appLockHelpLink,
            "https://test.url",
        )
        // Do not register resolve info

        runTest {
            val learnMoreText = application.getString(R.string.app_lock_page_main_footer_learn_more)
            onView(withText(learnMoreText)).check(doesNotExist())
        }
    }

    @Test
    fun onCreatePreferences_helpLinkWithSchemeResolvable_footerHasLearnMoreAction() {
        SettingsShadowResources.overrideResource(
            com.android.internal.R.string.config_appLockHelpLink,
            "http://test.url",
        )
        registerHelpLinkMockResolution("http://test.url")

        runTest {
            val learnMoreText = application.getString(R.string.app_lock_page_main_footer_learn_more)
            onView(withText(learnMoreText)).perform(scrollTo(), click())

            intended(allOf(hasAction(Intent.ACTION_VIEW), hasData("http://test.url".toUri())))
        }
    }

    @Test
    fun onCreatePreferences_footerHasFormattedBulletPoints() {
        runTest { fragment ->
            val footerPreference =
                fragment.findPreference<FooterPreference>(AppLockFragment.KEY_APP_LOCK_MAIN_FOOTER)
            val summary = footerPreference?.summary
            assertThat(summary).isInstanceOf(Spannable::class.java)
            val spannable = summary as Spannable

            // Verify BulletSpans exist and have correct gap width (40). Real string has 3 bullets.
            val bulletSpans = spannable.getSpans(0, spannable.length, BulletSpan::class.java)
            assertThat(bulletSpans).hasLength(3)
            assertThat(bulletSpans[0].gapWidth).isEqualTo(40)
        }
    }

    @Test
    fun onResume_refreshesIntroPreference() {
        // 1. Start with no biometrics enrolled
        whenever(biometricManager.enrollmentStatus).thenReturn(emptyMap())

        val scenario =
            launchFragmentInContainer<AppLockFragment>(themeResId = R.style.Theme_Settings)
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            val introPreference =
                fragment.findPreference<TopIntroPreference>(AppLockFragment.KEY_APP_LOCK_INTRO)
            val expectedTitle = application.getString(R.string.app_lock_intro_auth_pin)
            assertThat(introPreference?.title.toString()).isEqualTo(expectedTitle)

            // 2. Simulate user enrolling fingerprint while fragment is paused
            scenario.moveToState(Lifecycle.State.STARTED)
            whenever(biometricManager.enrollmentStatus)
                .thenReturn(
                    mapOf(
                        BiometricManager.TYPE_FINGERPRINT to
                            BiometricEnrollmentStatus(
                                BiometricManager.Authenticators.BIOMETRIC_STRONG,
                                /* enrollmentCount= */ 1,
                            )
                    )
                )

            // 3. Resume fragment
            scenario.moveToState(Lifecycle.State.RESUMED)

            // 4. Verify intro text updated to reflect new enrollment
            val expectedTitleFingerprint =
                application.getString(R.string.app_lock_intro_auth_fp_pin)
            assertThat(introPreference?.title.toString()).isEqualTo(expectedTitleFingerprint)
        }
        scenario.close()
    }

    @Test
    fun launch_preAuthenticated_doesNotShowBiometricPromptAndViewVisible() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }

        runTest(args) { fragment ->
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isFalse()
            assertThat(fragment.view?.visibility).isEqualTo(View.VISIBLE)
        }
    }

    @Test
    fun launch_notPreAuthenticated_showsBiometricPromptAndViewInvisible() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        runTest { fragment ->
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isTrue()
            assertThat(ShadowAppLockAuthHelper.lastCallback).isNotNull()
            assertThat(fragment.view?.visibility).isEqualTo(View.INVISIBLE)
        }
    }

    @Test
    fun launch_notPreAuthenticated_whenAlreadyAuthed_preservesAuth() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        AppLockAuthTracker.isAuthed = true
        ShadowAppLockAuthHelper.reset()

        val scenario =
            launchFragmentInContainer<AppLockFragment>(themeResId = R.style.Theme_Settings)
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(AppLockAuthTracker.isAuthed).isTrue()
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isFalse()
            assertThat(fragment.view?.visibility).isEqualTo(View.VISIBLE)
        }
        scenario.close()
    }

    @Test
    fun launch_deviceInsecure_showsContentWithoutPromptAndMissingLskfBanner() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        ShadowAppLockAuthHelper.reset()

        runTest { fragment ->
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isFalse()
            assertThat(fragment.view?.visibility).isEqualTo(View.VISIBLE)

            fragment.assertMissingLskfBanner(/* shown= */ true)
        }
    }

    @Test
    fun launch_deviceInsecure_hidesCategoryAndPreferences() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)

        runTest { fragment ->
            val category =
                fragment.findPreference<Preference>(
                    AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY
                )
            val seeAllPref =
                fragment.findPreference<Preference>(
                    AppLockMainAppListPreferenceController.KEY_SEE_ALL_PREF
                )
            val zeroStatePref =
                fragment.findPreference<Preference>(
                    AppLockMainAppListPreferenceController.KEY_ZERO_STATE_PREF
                )

            assertThat(category?.isVisible).isFalse()
            assertThat(seeAllPref?.isVisible).isFalse()
            assertThat(zeroStatePref?.isVisible).isFalse()
        }
    }

    @Test
    fun launch_deviceInsecure_missingLskfBannerPositiveClick_startsScreenLockSetup() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        ShadowAppLockAuthHelper.reset()

        runTest { fragment ->
            fragment.assertMissingLskfBanner(/* shown= */ true)

            val buttonText =
                application.getString(R.string.app_lock_missing_lskf_banner_positive_button)
            onView(withText(buttonText)).perform(click())

            intended(
                allOf(
                    hasAction(Settings.ACTION_BIOMETRIC_ENROLL),
                    hasExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    ),
                )
            )
        }
    }

    @Test
    fun launch_deviceInsecure_missingLskfBannerPositiveClick_whenBiometricEnrollThrows_fallsBack() {
        val biometricEnrollComponent =
            ComponentName(application.packageName, BiometricEnrollActivity::class.java.name)
        val originalBiometricEnrollEnabledState =
            application.packageManager.getComponentEnabledSetting(biometricEnrollComponent)
        shadowOf(application).checkActivities(true)
        try {
            shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
            ShadowAppLockAuthHelper.reset()

            // Disable BiometricEnrollActivity to trigger ActivityNotFoundException in
            // AppLockFragment.
            application.packageManager.setComponentEnabledSetting(
                biometricEnrollComponent,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )

            runTest { fragment ->
                fragment.assertMissingLskfBanner(/* shown= */ true)

                val buttonText =
                    application.getString(R.string.app_lock_missing_lskf_banner_positive_button)
                onView(withText(buttonText)).perform(click())

                intended(
                    allOf(
                        hasExtra(
                            SettingsActivity.EXTRA_SHOW_FRAGMENT,
                            ChooseLockGenericFragment::class.java.name,
                        ),
                        hasExtra(ChooseLockGenericFragment.HIDE_INSECURE_OPTIONS, true),
                    )
                )
            }
        } finally {
            application.packageManager.setComponentEnabledSetting(
                biometricEnrollComponent,
                originalBiometricEnrollEnabledState,
                PackageManager.DONT_KILL_APP,
            )
            shadowOf(application).checkActivities(false)
        }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_showsBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        runTestPreAuthed { fragment -> fragment.assertBiometricPromoBanner(/* shown= */ true) }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_onlyFingerprintSupported_showsFpPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        whenever(biometricManager.enrollmentStatus).thenReturn(
            mapOf(BiometricManager.TYPE_FINGERPRINT to BiometricEnrollmentStatus(
                BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0)))

        runTestPreAuthed { fragment ->
            fragment.assertBiometricPromoBanner(
                /* shown= */ true,
                expectedTitleRes = R.string.app_lock_promote_biometrics_banner_title_fp,
            )
        }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_onlyFaceSupported_showsFacePromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        whenever(biometricManager.enrollmentStatus).thenReturn(
            mapOf(BiometricManager.TYPE_FACE to BiometricEnrollmentStatus(
                BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0)))

        runTestPreAuthed { fragment ->
            fragment.assertBiometricPromoBanner(
                /* shown= */ true,
                expectedTitleRes = R.string.app_lock_promote_biometrics_banner_title_face,
            )
        }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_bothFpAndFaceSupported_showsFpFacePromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        whenever(biometricManager.enrollmentStatus).thenReturn(
            mapOf(
                BiometricManager.TYPE_FINGERPRINT to BiometricEnrollmentStatus(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0),
                BiometricManager.TYPE_FACE to BiometricEnrollmentStatus(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0),
            ))

        runTestPreAuthed { fragment ->
            fragment.assertBiometricPromoBanner(
                /* shown= */ true,
                expectedTitleRes = R.string.app_lock_promote_biometrics_banner_title_fp_face,
            )
        }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_fpStrongFaceWeak_showsFpPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        whenever(biometricManager.enrollmentStatus).thenReturn(
            mapOf(
                BiometricManager.TYPE_FINGERPRINT to BiometricEnrollmentStatus(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG, /* enrollmentCount= */ 0),
                BiometricManager.TYPE_FACE to BiometricEnrollmentStatus(
                    BiometricManager.Authenticators.BIOMETRIC_CONVENIENCE,
                    /* enrollmentCount= */ 0),
            ))

        runTestPreAuthed { fragment ->
            fragment.assertBiometricPromoBanner(
                /* shown= */ true,
                expectedTitleRes = R.string.app_lock_promote_biometrics_banner_title_fp,
            )
        }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_neitherFpNorFaceSupported_hidesBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        whenever(biometricManager.enrollmentStatus).thenReturn(emptyMap())

        runTestPreAuthed { fragment -> fragment.assertBiometricPromoBanner(/* shown= */ false) }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_biometricPromoPositiveClick_startsBiometricEnroll() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        runTestPreAuthed { fragment ->
            val buttonText =
                application.getString(R.string.app_lock_promote_biometrics_banner_positive_button)
            onView(withText(buttonText)).perform(click())

            intended(
                allOf(
                    hasAction(Settings.ACTION_BIOMETRIC_ENROLL),
                    hasExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.BIOMETRIC_STRONG,
                    ),
                )
            )
        }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_biometricPromoNegativeClick_dismissesBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        runTestPreAuthed { fragment ->
            val banner = fragment.findBanner()
            assertNotNull(banner)
            assertThat(banner.isVisible).isTrue()

            val buttonText =
                application.getString(R.string.app_lock_promote_biometrics_banner_negative_button)
            onView(withText(buttonText)).perform(click())

            assertThat(banner.isVisible).isFalse()

            // Verify state is saved in shared preferences.
            val sharedPrefs =
                fragment
                    .requireContext()
                    .getSharedPreferences(AppLockFragment.SHARED_PREFS_NAME, Context.MODE_PRIVATE)
            val isDismissed =
                sharedPrefs.getBoolean(
                    AppLockFragment.KEY_BIOMETRIC_BANNER_DISMISSED,
                    /* defValue= */ false,
                )

            assertThat(isDismissed).isTrue()
        }
    }

    @Test
    fun launch_deviceSecure_biometricsEnrolled_doesNotShowBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        runTestPreAuthed { fragment -> fragment.assertBiometricPromoBanner(/* shown= */ false) }
    }

    @Test
    fun launch_deviceSecure_noBiometricHardware_doesNotShowBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)

        runTestPreAuthed { fragment -> fragment.assertBiometricPromoBanner(/* shown= */ false) }
    }

    @Test
    fun launch_deviceSecure_noBiometrics_biometricPromoDismissed_doesNotShowBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        val sharedPrefs =
            application.getSharedPreferences(
                AppLockFragment.SHARED_PREFS_NAME,
                Context.MODE_PRIVATE,
            )
        sharedPrefs.edit().putBoolean(AppLockFragment.KEY_BIOMETRIC_BANNER_DISMISSED, true).apply()

        runTestPreAuthed { fragment -> fragment.assertBiometricPromoBanner(/* shown= */ false) }
    }

    @Test
    fun launch_deviceInsecure_resetsBiometricPromoDismissed() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        val sharedPrefs =
            application.getSharedPreferences(
                AppLockFragment.SHARED_PREFS_NAME,
                Context.MODE_PRIVATE,
            )
        sharedPrefs.edit().putBoolean(AppLockFragment.KEY_BIOMETRIC_BANNER_DISMISSED, true).apply()

        runTest { fragment ->
            val isDismissed =
                sharedPrefs.getBoolean(
                    AppLockFragment.KEY_BIOMETRIC_BANNER_DISMISSED,
                    /* defValue= */ false,
                )

            assertThat(isDismissed).isFalse()
        }
    }

    @Test
    fun lifecycle_fromStoppedToResumed_deviceInsecureToSecure_showsBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
        ShadowAppLockAuthHelper.reset()

        val scenario = launchFragmentPreAuthed()
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            fragment.assertMissingLskfBanner(/* shown= */ true)

            scenario.moveToState(Lifecycle.State.CREATED)
            shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
            whenever(
                    biometricManager.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                    )
                )
                .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

            scenario.moveToState(Lifecycle.State.RESUMED)
            ShadowLooper.idleMainLooper()
            triggerAuthenticationSuccess()

            fragment.assertBiometricPromoBanner(/* shown= */ true)
        }
        scenario.close()
    }

    @Test
    fun lifecycle_fromStoppedToResumed_deviceSecureToInsecure_showsMissingLskfBanner() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        val scenario = launchFragmentPreAuthed()
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            fragment.assertBiometricPromoBanner(/* shown= */ true)

            scenario.moveToState(Lifecycle.State.CREATED)
            shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)

            scenario.moveToState(Lifecycle.State.RESUMED)
            ShadowLooper.idleMainLooper()

            fragment.assertMissingLskfBanner(/* shown= */ true)
        }
        scenario.close()
    }

    @Test
    fun lifecycle_fromStoppedToResumed_biometricsEnrolledWhileStopped_hidesBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        val scenario = launchFragmentPreAuthed()
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            fragment.assertBiometricPromoBanner(/* shown= */ true)

            scenario.moveToState(Lifecycle.State.CREATED)
            whenever(
                    biometricManager.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                    )
                )
                .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

            scenario.moveToState(Lifecycle.State.RESUMED)
            ShadowLooper.idleMainLooper()
            triggerAuthenticationSuccess()

            fragment.assertBiometricPromoBanner(/* shown= */ false)
        }
        scenario.close()
    }

    @Test
    fun lifecycle_fromStoppedToResumed_biometricsUnenrolledWhileStopped_showsBiometricPromo() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()
        whenever(biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        val scenario = launchFragmentPreAuthed()
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            fragment.assertBiometricPromoBanner(/* shown= */ false)

            scenario.moveToState(Lifecycle.State.CREATED)
            whenever(
                    biometricManager.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                    )
                )
                .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

            scenario.moveToState(Lifecycle.State.RESUMED)
            ShadowLooper.idleMainLooper()
            triggerAuthenticationSuccess()

            fragment.assertBiometricPromoBanner(/* shown= */ true)
        }
        scenario.close()
    }

    @Test
    fun onStop_resetsAuth_showsBiometricPromptAndViewInvisibleOnRestart() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        val scenario = launchFragmentPreAuthed()
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isFalse()
            assertThat(fragment.view?.visibility).isEqualTo(View.VISIBLE)

            scenario.moveToState(Lifecycle.State.CREATED)
            ShadowLooper.idleMainLooper()

            scenario.moveToState(Lifecycle.State.RESUMED)
            ShadowLooper.idleMainLooper()

            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isTrue()
            assertThat(fragment.view?.visibility).isEqualTo(View.INVISIBLE)
        }
        scenario.close()
    }

    @Test
    fun onStop_resetsTransitioningFlag() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        AppLockAuthTracker.isTransitioningToSpa = true

        val scenario =
            launchFragmentInContainer<AppLockFragment>(themeResId = R.style.Theme_Settings)
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(AppLockAuthTracker.isTransitioningToSpa).isTrue()

            scenario.moveToState(Lifecycle.State.CREATED)
            ShadowLooper.idleMainLooper()

            assertThat(AppLockAuthTracker.isTransitioningToSpa).isFalse()
        }
        scenario.close()
    }

    @Test
    fun rotation_preservesAuthAndViewVisible() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        val scenario = launchFragmentPreAuthed()
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isFalse()
            assertThat(fragment.view?.visibility).isEqualTo(View.VISIBLE)
        }

        scenario.recreate()

        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isFalse()
            assertThat(fragment.view?.visibility).isEqualTo(View.VISIBLE)
        }
        scenario.close()
    }

    @Test
    fun rotationWhileStopped_preservesAuth() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }

        val scenario =
            launchFragmentInContainer<AppLockFragment>(
                fragmentArgs = args,
                themeResId = R.style.Theme_Settings,
            )
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(AppLockAuthTracker.isAuthed).isTrue()

            // Simulate transition to SPA
            AppLockAuthTracker.isTransitioningToSpa = true
            scenario.moveToState(Lifecycle.State.CREATED) // Stop the fragment
            ShadowLooper.idleMainLooper()

            // Auth should be preserved on stop because transitioning to SPA
            assertThat(AppLockAuthTracker.isAuthed).isTrue()

            // Now recreate (rotate) while stopped
            scenario.recreate()
            ShadowLooper.idleMainLooper()

            // Auth should still be true (not overwritten to false by recreated fragment)
            assertThat(AppLockAuthTracker.isAuthed).isTrue()
        }
        scenario.close()
    }

    @Test
    fun rotation_preservesPendingPackageToEnableAppLock() {
        val testPackage = "com.test.pending"

        // Launch the fragment in a pre-authenticated state to bypass the initial biometric prompt
        // and ensure the controller is fully initialized.
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }
        val scenario =
            launchFragmentInContainer<AppLockFragment>(
                fragmentArgs = args,
                themeResId = R.style.Theme_Settings,
            )

        // Simulate the user toggling an app that requires a permission review, which stores the
        // target package name in the controller's pending state.
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            val controller = fragment.use(AppLockMainAppListPreferenceController::class.java)
            assertThat(controller).isNotNull()
            controller.pendingAppLockEnablement = PendingAppLockEnablement(testPackage, testPackage)
        }

        // Simulate a device configuration change, causing the fragment and its controller to be
        // destroyed and recreated.
        scenario.recreate()

        // Verify that the newly recreated fragment successfully restored the pending package from
        // its saved instance state and attached it to the new controller instance.
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            val controller = fragment.use(AppLockMainAppListPreferenceController::class.java)
            assertThat(controller).isNotNull()
            assertThat(controller.pendingAppLockEnablement)
                .isEqualTo(PendingAppLockEnablement(testPackage, testPackage))
        }
        scenario.close()
    }

    @Test
    fun saveDisplayedPackageOrderForAppListController_savesOrderToBundle() {
        val testPkgA = "pkg.A"
        val testPkgB = "pkg.B"
        val fragment = AppLockFragment()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller =
            AppLockMainAppListPreferenceController(
                context,
                AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY,
            )

        // Populate displayedApps list inside the controller via reflection
        val displayedApps =
            ReflectionHelpers.getField<MutableList<ApplicationsState.AppEntry>>(
                controller,
                "displayedApps",
            )

        val appA =
            ApplicationsState.AppEntry(
                context,
                ApplicationInfo().apply { packageName = testPkgA },
                /* id= */ 1,
            )
        val appB =
            ApplicationsState.AppEntry(
                context,
                ApplicationInfo().apply { packageName = testPkgB },
                /* id= */ 2,
            )

        synchronized(displayedApps) {
            displayedApps.add(appA)
            displayedApps.add(appB)
        }

        // Inject the real controller into the fragment's preference controllers map.
        val controllersMap = mutableMapOf<Class<*>, List<AbstractPreferenceController>>()
        controllersMap[AppLockMainAppListPreferenceController::class.java] = listOf(controller)
        ReflectionHelpers.setField(fragment, "mPreferenceControllers", controllersMap)

        // Invoke the private saveDisplayedPackageOrderForAppListController(Bundle) method.
        val bundle = Bundle()
        ReflectionHelpers.callInstanceMethod<Void>(
            fragment,
            "saveDisplayedPackageOrderForAppListController",
            ReflectionHelpers.ClassParameter.from(Bundle::class.java, bundle),
        )

        // Verify the bundle contains the package order.
        assertThat(bundle.getStringArrayList("displayed_package_order"))
            .containsExactly(testPkgA, testPkgB)
            .inOrder()
    }

    @Test
    fun securityStateChange_hidesCategoryAndPreferences() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }

        val scenario =
            launchFragmentInContainer<AppLockFragment>(
                fragmentArgs = args,
                themeResId = R.style.Theme_Settings,
            )
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            val category1 =
                fragment.findPreference<Preference>(
                    AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY
                )
            assertThat(category1).isNotNull()

            // Stop, change security to insecure, and restart
            scenario.moveToState(Lifecycle.State.CREATED)
            shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)
            ShadowLooper.idleMainLooper()

            scenario.moveToState(Lifecycle.State.RESUMED)
            ShadowLooper.idleMainLooper()

            val category2 =
                fragment.findPreference<Preference>(
                    AppLockMainAppListPreferenceController.KEY_APPS_CATEGORY
                )
            assertThat(category2).isSameInstanceAs(category1)
            assertThat(category2?.isVisible).isFalse()
        }
        scenario.close()
    }

    @Test
    fun launch_privateSpaceSupported_promoPreferencesVisible() {
        AppLockTestHelper.setPrivateSpaceSupported(application, true)
        runTest { fragment ->
            val descPref =
                fragment.findPreference<FooterPreference>(AppLockFragment.KEY_PRIVATE_SPACE_FOOTER)
            val buttonPref =
                fragment.findPreference<ButtonPreference>(
                    AppLockFragment.KEY_PRIVATE_SPACE_BUTTON_PREF
                )

            assertThat(descPref).isNotNull()
            assertThat(descPref?.isVisible).isTrue()
            assertThat(descPref?.summary.toString())
                .isEqualTo(application.getString(R.string.app_lock_private_space_footer))

            assertThat(buttonPref).isNotNull()
            assertThat(buttonPref?.isVisible).isTrue()

            // Verify order
            val footerPref =
                fragment.findPreference<FooterPreference>(AppLockFragment.KEY_APP_LOCK_MAIN_FOOTER)
            assertThat(footerPref?.order).isEqualTo(AppLockFragment.MAIN_FOOTER_PREFERENCE_ORDER)
            assertThat(descPref?.order).isEqualTo(AppLockFragment.MAIN_FOOTER_PREFERENCE_ORDER + 1)
            assertThat(buttonPref?.order)
                .isEqualTo(AppLockFragment.MAIN_FOOTER_PREFERENCE_ORDER + 2)
        }
    }

    @Test
    fun launch_privateSpaceNotSupported_promoPreferencesInvisible() {
        AppLockTestHelper.setPrivateSpaceSupported(application, false)
        runTest { fragment ->
            val descPref =
                fragment.findPreference<FooterPreference>(AppLockFragment.KEY_PRIVATE_SPACE_FOOTER)
            val buttonPref =
                fragment.findPreference<ButtonPreference>(
                    AppLockFragment.KEY_PRIVATE_SPACE_BUTTON_PREF
                )

            assertThat(descPref?.isVisible).isFalse()
            assertThat(buttonPref?.isVisible).isFalse()
        }
    }

    @Test
    fun onPermissionReviewResult_withPackageName_enablesAppLock() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        val spyPackageManager = spy(application.packageManager)
        doReturn(true).whenever(spyPackageManager).setPackageAppLockEnabled(any(), anyBoolean())
        ReflectionHelpers.setField(application.baseContext, "mPackageManager", spyPackageManager)

        runTestPreAuthed { fragment ->
            val controller = fragment.use(AppLockMainAppListPreferenceController::class.java)
            assertNotNull(controller)
            controller?.pendingAppLockEnablement =
                PendingAppLockEnablement(TEST_PACKAGE_NAME, TEST_PACKAGE_NAME)

            val resultIntent =
                Intent().apply { putExtra(Intent.EXTRA_PACKAGE_NAME, TEST_PACKAGE_NAME) }
            fragment.onPermissionReviewResult(Activity.RESULT_OK, resultIntent)

            assertThat(controller?.pendingAppLockEnablement).isNull()
            verify(spyPackageManager).setPackageAppLockEnabled(TEST_PACKAGE_NAME, true)
        }
    }

    @Test
    fun onPermissionReviewResult_emptyPackageName_delegatesNullToController() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        val spyPackageManager = spy(application.packageManager)
        doReturn(true).whenever(spyPackageManager).setPackageAppLockEnabled(any(), anyBoolean())
        ReflectionHelpers.setField(application.baseContext, "mPackageManager", spyPackageManager)

        runTestPreAuthed { fragment ->
            val controller = fragment.use(AppLockMainAppListPreferenceController::class.java)
            assertNotNull(controller)
            controller?.pendingAppLockEnablement =
                PendingAppLockEnablement(TEST_PACKAGE_NAME, TEST_PACKAGE_NAME)

            val resultIntentWithEmptyPkg =
                Intent().apply { putExtra(Intent.EXTRA_PACKAGE_NAME, "") }
            fragment.onPermissionReviewResult(Activity.RESULT_CANCELED, resultIntentWithEmptyPkg)

            assertThat(controller?.pendingAppLockEnablement).isNull()
            verify(spyPackageManager, never()).setPackageAppLockEnabled(any(), anyBoolean())
        }
    }

    @Test
    fun clickPrivateSpaceButton_launchesPromoDialog() {
        AppLockTestHelper.setPrivateSpaceSupported(application, true)
        runTest { fragment ->
            fragment.scrollToPreference(AppLockFragment.KEY_PRIVATE_SPACE_BUTTON_PREF)
            ShadowLooper.idleMainLooper()

            onView(withText(R.string.app_lock_private_space_promo_title)).perform(click())
            ShadowLooper.idleMainLooper()

            val promoFragment =
                fragment.childFragmentManager.findFragmentByTag(
                    AppLockPrivateSpacePromoFragment.DIALOG_TAG
                )
            assertThat(promoFragment).isNotNull()
            assertThat(promoFragment).isInstanceOf(AppLockPrivateSpacePromoFragment::class.java)
        }
    }

    @Test
    fun setUpMainFooter_trimsTrailingNewlines() {
        runTest { fragment ->
            val footerPreference =
                fragment.findPreference<FooterPreference>(AppLockFragment.KEY_APP_LOCK_MAIN_FOOTER)
            val summary = footerPreference?.summary.toString()
            assertThat(summary.endsWith("\n")).isFalse()
            assertThat(summary.trim()).isEqualTo(summary)
        }
    }

    @Test
    fun onAuthError_finishesActivity() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)
        ShadowAppLockAuthHelper.reset()

        val scenario =
            launchFragmentInContainer<AppLockFragment>(themeResId = R.style.Theme_Settings)
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isTrue()
            assertThat(ShadowAppLockAuthHelper.lastCallback).isNotNull()

            // Trigger error
            ShadowAppLockAuthHelper.lastCallback!!.onAuthenticationError(
                BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                "User cancelled",
            )
            ShadowLooper.idleMainLooper()

            assertThat(fragment.activity?.isFinishing).isTrue()
        }
        scenario.close()
    }

    @Test
    fun launch_deviceSecure_appListNotLoaded_showsLoadingSpinner() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), /* secure= */ true)

        // Custom mock setup for this test: we do NOT call onLoadEntriesCompleted immediately,
        // so the app list remains in loading state.
        val mockApplicationsState = mock(ApplicationsState::class.java)
        val mockSession = mock(ApplicationsState.Session::class.java)
        whenever(mockApplicationsState.newSession(any(), any())).thenReturn(mockSession)
        ReflectionHelpers.setStaticField(
            ApplicationsState::class.java,
            /* fieldName= */ "sInstance",
            mockApplicationsState,
        )

        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, /* value= */ true) }
        val scenario =
            launchFragmentInContainer<AppLockFragment>(
                fragmentArgs = args,
                themeResId = R.style.Theme_Settings,
            )
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            val loadingContainer = fragment.view?.findViewById<View>(R.id.loading_container)
            val recyclerView = fragment.view?.findViewById<View>(R.id.recycler_view)

            assertThat(loadingContainer?.visibility).isEqualTo(View.VISIBLE)
            assertThat(recyclerView?.visibility).isEqualTo(View.INVISIBLE)
        }
        scenario.close()
    }

    @Test
    fun launch_deviceSecure_appListLoadsLater_hidesLoadingSpinner() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), /* secure= */ true)

        val mockApplicationsState = mock(ApplicationsState::class.java)
        val mockSession = mock(ApplicationsState.Session::class.java)
        whenever(mockApplicationsState.newSession(any(), any())).thenReturn(mockSession)
        ReflectionHelpers.setStaticField(
            ApplicationsState::class.java,
            /* fieldName= */ "sInstance",
            mockApplicationsState,
        )

        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, /* value= */ true) }
        val scenario =
            launchFragmentInContainer<AppLockFragment>(
                fragmentArgs = args,
                themeResId = R.style.Theme_Settings,
            )
        scenario.onFragment { fragment ->
            ShadowLooper.idleMainLooper()
            val loadingContainer = fragment.view?.findViewById<View>(R.id.loading_container)
            val recyclerView = fragment.view?.findViewById<View>(R.id.recycler_view)

            assertThat(loadingContainer?.visibility).isEqualTo(View.VISIBLE)
            assertThat(recyclerView?.visibility).isEqualTo(View.INVISIBLE)

            val controller = fragment.use(AppLockMainAppListPreferenceController::class.java)
            assertNotNull(controller)
            controller.listener?.onAppListLoaded()
            ShadowLooper.idleMainLooper()

            assertThat(loadingContainer?.visibility).isEqualTo(View.INVISIBLE)
            assertThat(recyclerView?.visibility).isEqualTo(View.VISIBLE)
        }
        scenario.close()
    }

    private fun AppLockFragment.findBanner(): BannerMessagePreference? {
        return preferenceScreen.findPreference(AppLockFragment.KEY_APP_LOCK_BANNER)
    }

    /** Asserts the state of the Missing LSKF (Screen Lock) warning banner. */
    private fun AppLockFragment.assertMissingLskfBanner(shown: Boolean) {
        val banner = findBanner()
        assertNotNull(banner)
        if (!shown) {
            assertThat(banner.isVisible).isFalse()
            return
        }
        assertThat(banner.isVisible).isTrue()

        scrollToPreference(AppLockFragment.KEY_APP_LOCK_BANNER)
        ShadowLooper.idleMainLooper()

        assertThat(banner.title)
            .isEqualTo(application.getString(R.string.app_lock_missing_lskf_banner_title))

        // Positive button should be displayed.
        val positiveButtonText =
            application.getString(R.string.app_lock_missing_lskf_banner_positive_button)
        onView(withText(positiveButtonText)).check(matches(isDisplayed()))

        // Negative button should not exist for this banner state.
        onView(
                withText(
                    application.getString(
                        R.string.app_lock_promote_biometrics_banner_negative_button
                    )
                )
            )
            .check(doesNotExist())
    }

    /** Asserts the state of the Biometric Promotion banner. */
    private fun AppLockFragment.assertBiometricPromoBanner(
        shown: Boolean,
        expectedTitleRes: Int = R.string.app_lock_promote_biometrics_banner_title_fp_face,
    ) {
        val banner = findBanner()
        assertNotNull(banner)
        if (!shown) {
            assertThat(banner.isVisible).isFalse()
            return
        }
        assertThat(banner.isVisible).isTrue()

        scrollToPreference(AppLockFragment.KEY_APP_LOCK_BANNER)
        ShadowLooper.idleMainLooper()

        assertThat(banner.title).isEqualTo(application.getString(expectedTitleRes))

        // Verify both buttons are displayed for the promotion.
        val positiveButtonText =
            application.getString(R.string.app_lock_promote_biometrics_banner_positive_button)
        val negativeButtonText =
            application.getString(R.string.app_lock_promote_biometrics_banner_negative_button)
        onView(withText(positiveButtonText)).check(matches(isDisplayed()))
        onView(withText(negativeButtonText)).check(matches(isDisplayed()))
    }

    private fun registerHelpLinkMockResolution(url: String) {
        val componentName = android.content.ComponentName("fake.package", "fake.class")
        val activityInfo =
            ActivityInfo().apply {
                packageName = "fake.package"
                name = "fake.class"
            }
        val shadowPackageManager = shadowOf(application.packageManager)

        shadowPackageManager.addOrUpdateActivity(activityInfo)

        val uri = url.toUri()
        val intentFilter =
            android.content.IntentFilter(Intent.ACTION_VIEW).apply {
                addDataScheme(uri.scheme)
                addDataAuthority(uri.host, if (uri.port != -1) uri.port.toString() else null)
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
            }

        shadowPackageManager.addIntentFilterForActivity(componentName, intentFilter)
    }

    enum class AuthIntroTestCase(
        val fingerprintCount: Int,
        val faceCount: Int,
        val credentialType: Int,
        val expectedStringResId: Int,
        val fingerprintStrength: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
        val faceStrength: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ) {
        // Group 1: Biometrics None
        PIN_ONLY(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_pin,
        ),
        PATTERN_ONLY(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = R.string.app_lock_intro_auth_pattern,
        ),
        PASSWORD_ONLY(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = R.string.app_lock_intro_auth_password,
        ),

        // Group 2: Biometrics FP (Single)
        FP_PIN(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_fp_pin,
        ),
        FP_PATTERN(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = R.string.app_lock_intro_auth_fp_pattern,
        ),
        FP_PASSWORD(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = R.string.app_lock_intro_auth_fp_password,
        ),

        // Group 3: Biometrics Face (Single)
        FACE_PIN(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_face_pin,
        ),
        FACE_PATTERN(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = R.string.app_lock_intro_auth_face_pattern,
        ),
        FACE_PASSWORD(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = R.string.app_lock_intro_auth_face_password,
        ),

        // Group 4: Biometrics Both (Single)
        FP_FACE_PIN(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_fp_face_pin,
        ),
        FP_FACE_PATTERN(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PATTERN,
            expectedStringResId = R.string.app_lock_intro_auth_fp_face_pattern,
        ),
        FP_FACE_PASSWORD(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PASSWORD,
            expectedStringResId = R.string.app_lock_intro_auth_fp_face_password,
        ),

        // Group 5: Biometrics Multiple (2 FPs, 2 Faces)
        FP_MULTIPLE_PIN(
            fingerprintCount = 2,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_fp_pin,
        ),
        FACE_MULTIPLE_PIN(
            fingerprintCount = 0,
            faceCount = 2,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_face_pin,
        ),
        FP_MULTIPLE_FACE_MULTIPLE_PIN(
            fingerprintCount = 2,
            faceCount = 2,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_fp_face_pin,
        ),

        // Group 6: Weak / Convenience Biometrics (Ignored)
        FP_WEAK_PIN(
            fingerprintCount = 1,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_pin,
            fingerprintStrength = BiometricManager.Authenticators.BIOMETRIC_WEAK,
        ),
        FACE_CONVENIENCE_PIN(
            fingerprintCount = 0,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_pin,
            faceStrength = BiometricManager.Authenticators.BIOMETRIC_CONVENIENCE,
        ),
        FP_WEAK_FACE_STRONG_PIN(
            fingerprintCount = 1,
            faceCount = 1,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_PIN,
            expectedStringResId = R.string.app_lock_intro_auth_face_pin,
            fingerprintStrength = BiometricManager.Authenticators.BIOMETRIC_WEAK,
        ),

        // Group 7: Fallbacks
        MISSING_LOCK(
            fingerprintCount = 0,
            faceCount = 0,
            credentialType = LockPatternUtils.CREDENTIAL_TYPE_NONE,
            expectedStringResId = R.string.app_lock_intro_auth_missing_lock,
        ),
    }

    companion object {
        private const val TEST_PACKAGE_NAME = "com.test.target.app"
    }
}
