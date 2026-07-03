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
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.security.applock.AppLockManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.rule.IntentsRule
import com.android.settings.SettingsActivity
import com.android.settings.testutils.shadow.ShadowAppLockAuthHelper
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when` as whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowKeyguardManager
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowKeyguardManager::class, ShadowAppLockAuthHelper::class])
class AppLockAuthenticationActivityTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    @get:Rule val intentsRule = IntentsRule()

    private lateinit var shadowKeyguardManager: ShadowKeyguardManager
    private lateinit var mockAppLockManager: AppLockManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)!!
        shadowKeyguardManager = shadowOf(keyguardManager)
        ShadowAppLockAuthHelper.reset()

        // TODO(b/507668866): Create a proper ShadowAppLockManager instead of manually
        //  mocking it here.
        mockAppLockManager = mock(AppLockManager::class.java)
        shadowOf(context as Application)
            .setSystemService(Context.APP_LOCK_SERVICE, mockAppLockManager)
        whenever(mockAppLockManager.isAppLockSupportedForDevice()).thenReturn(true)
        whenever(mockAppLockManager.isAppLockSupportedForUser(anyInt())).thenReturn(true)
    }

    @After
    fun tearDown() {
        ShadowAppLockAuthHelper.reset()
    }

    private fun launchActivity(
        testBlock: (ActivityScenario<AppLockAuthenticationActivity>) -> Unit
    ) {
        ActivityScenario.launch(AppLockAuthenticationActivity::class.java).use { scenario ->
            testBlock(scenario)
        }
    }

    @Test
    @DisableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun onCreate_appLockNotAvailable_finishesActivity() {
        launchActivity { scenario ->
            assertThat(scenario.state).isEqualTo(Lifecycle.State.DESTROYED)
            assertThat(Intents.getIntents()).isEmpty()
        }
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun onCreate_deviceInsecure_launchesFragmentDirectly() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), false)

        launchActivity { scenario ->
            // Activity should finish itself immediately
            assertThat(scenario.state).isEqualTo(Lifecycle.State.DESTROYED)

            // Verify it launched SubSettings with AppLockFragment
            intended(
                hasExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT, AppLockFragment::class.java.name)
            )

            // Verify it passed KEY_PRE_AUTHED as true
            val intent = Intents.getIntents().last()
            val args = intent.getBundleExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS)
            assertThat(args).isNotNull()
            assertThat(args!!.getBoolean(AppLockFragment.KEY_PRE_AUTHED)).isTrue()
        }
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun onCreate_deviceSecure_showsBiometricPrompt() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)

        launchActivity { scenario ->
            assertThat(ShadowAppLockAuthHelper.showPromptCalled).isTrue()
            assertThat(ShadowAppLockAuthHelper.lastCallback).isNotNull()

            // Activity should NOT be destroyed (waiting for biometric auth)
            assertThat(scenario.state).isNotEqualTo(Lifecycle.State.DESTROYED)

            // Verify no intent was sent yet
            assertThat(Intents.getIntents()).isEmpty()
        }
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun onAuthSucceeded_launchesFragment() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)

        launchActivity { scenario ->
            assertThat(ShadowAppLockAuthHelper.lastCallback).isNotNull()

            // Trigger success callback
            ShadowAppLockAuthHelper.lastCallback!!.onAuthenticationSucceeded(
                mockAuthenticationResult()
            )
            ShadowLooper.idleMainLooper()

            // Activity should finish itself
            scenario.onActivity { activity -> assertThat(activity.isFinishing).isTrue() }

            // Verify it launched SubSettings with AppLockFragment
            intended(
                hasExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT, AppLockFragment::class.java.name)
            )

            // Verify it passed KEY_PRE_AUTHED as true
            val intent = Intents.getIntents().last()
            val args = intent.getBundleExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS)
            assertThat(args).isNotNull()
            assertThat(args!!.getBoolean(AppLockFragment.KEY_PRE_AUTHED)).isTrue()
        }
    }

    @Test
    @EnableFlags(
        android.security.Flags.FLAG_APP_LOCK_APIS,
        android.security.Flags.FLAG_APP_LOCK_CORE,
    )
    fun onAuthFailed_finishesActivity() {
        shadowKeyguardManager.setIsDeviceSecure(UserHandle.myUserId(), true)

        launchActivity { scenario ->
            assertThat(ShadowAppLockAuthHelper.lastCallback).isNotNull()

            // Trigger error callback (user cancelled)
            ShadowAppLockAuthHelper.lastCallback!!.onAuthenticationError(
                BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                "User cancelled",
            )
            ShadowLooper.idleMainLooper()

            // Activity should finish itself
            scenario.onActivity { activity -> assertThat(activity.isFinishing).isTrue() }

            // Verify no settings fragment was launched
            val launchedSettingsIntents =
                Intents.getIntents().filter {
                    it.getStringExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT) ==
                        AppLockFragment::class.java.name
                }
            assertThat(launchedSettingsIntents).isEmpty()
        }
    }

    private fun mockAuthenticationResult(): BiometricPrompt.AuthenticationResult {
        return mock(BiometricPrompt.AuthenticationResult::class.java)
    }
}
