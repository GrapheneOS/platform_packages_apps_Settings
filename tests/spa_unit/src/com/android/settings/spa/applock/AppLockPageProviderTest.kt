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

package com.android.settings.spa.applock

import android.app.Activity
import android.app.ActivityManager.TaskDescription
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.UserManager
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.security.Flags
import android.security.applock.AppLockManager
import android.security.applock.IAppLockManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.safetycenter.ui.applock.AppLockActivityHelper
import com.android.settingslib.Utils.getColorAttrDefaultColor
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.atLeastOnce
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
@EnableFlags(Flags.FLAG_APP_LOCK_APIS, Flags.FLAG_APP_LOCK_CORE)
class AppLockPageProviderTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockKeyguardManager = mock<KeyguardManager>()
    private val mockUserManager = mock<UserManager>()
    private val mockIAppLockManager = mock<IAppLockManager>()
    private val appLockManager = AppLockManager(mockIAppLockManager)

    private lateinit var realActivity: ComponentActivity
    private lateinit var context: Context
    private lateinit var spyPackageManager: PackageManager
    private var permissionReviewCallback: ((ActivityResult) -> Unit)? = null

    @Before
    fun setUp() {
        realActivity = composeTestRule.activity
        spyPackageManager = spy(realActivity.packageManager)
        doReturn(true).whenever(spyPackageManager).setPackageAppLockEnabled(any(), any())

        val spyActivity = spy(realActivity)
        doReturn(mockKeyguardManager)
            .whenever(spyActivity)
            .getSystemService(KeyguardManager::class.java)
        doReturn(mockUserManager).whenever(spyActivity).getSystemService(UserManager::class.java)
        // TODO(b/507668866): Create a proper ShadowAppLockManager instead of manually
        //  mocking it here.
        doReturn(appLockManager).whenever(spyActivity).getSystemService(AppLockManager::class.java)
        doReturn(spyPackageManager).whenever(spyActivity).packageManager
        context = spyActivity

        val spyApplication = spy(ApplicationProvider.getApplicationContext<Application>())
        doReturn(mockUserManager).whenever(spyApplication).getSystemService(UserManager::class.java)
        doReturn(appLockManager)
            .whenever(spyApplication)
            .getSystemService(AppLockManager::class.java)
        doReturn(spyPackageManager).whenever(spyApplication).packageManager
        doReturn(spyApplication).whenever(spyActivity).applicationContext

        AppLockAuthTracker.resetForTesting()
        // Default mock behaviors to prevent crashes during list model initialization
        whenever(mockUserManager.userProfiles).thenReturn(emptyList())
        whenever(mockIAppLockManager.isAppLockSupportedForDevice()).thenReturn(true)
        whenever(mockIAppLockManager.isAppLockSupportedForUser(any())).thenReturn(true)

        permissionReviewCallback = null
        AppLockPageProvider.setInjectorForTesting(
            object : AppLockPageProvider.Injector() {
                override fun onPermissionReviewResult(callback: (ActivityResult) -> Unit) {
                    permissionReviewCallback = callback
                }
            }
        )
    }

    @After
    fun tearDown() {
        AppLockAuthTracker.resetForTesting()
        AppLockPageProvider.setInjectorForTesting(null)
    }

    @Test
    fun name_isCorrect() {
        assertThat(AppLockPageProvider.name).isEqualTo("AppLockList")
    }

    @Test
    fun whenDeviceInsecure_finishesActivity() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        // Verify that the activity is finished or finishing
        assertThat(realActivity.isFinishing).isTrue()
    }

    @Test
    fun whenAppLockNotSupportedForDevice_finishesActivity() {
        whenever(mockIAppLockManager.isAppLockSupportedForDevice()).thenReturn(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        assertThat(realActivity.isFinishing).isTrue()
    }

    @Test
    fun whenAppLockNotSupportedForUser_finishesActivity() {
        whenever(mockIAppLockManager.isAppLockSupportedForUser(any())).thenReturn(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        assertThat(realActivity.isFinishing).isTrue()
    }

    @Test
    fun whenDeviceSecureAndNotAuthed_showsAuthScreen() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }

        // The auth screen is shown (list title "App Lock" does not exist because semantics are
        // cleared)
        composeTestRule
            .onNodeWithText(context.getString(R.string.app_lock_page_title))
            .assertDoesNotExist()
    }

    @Test
    fun whenDeviceSecureAndAuthed_showsContent() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = true

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }

        // Content is shown (title "App Lock" is visible)
        composeTestRule
            .onNodeWithText(context.getString(R.string.app_lock_page_title))
            .assertIsDisplayed()
    }

    @Test
    fun onStop_whenNotFinishing_resetsIsAuthed() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = true

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }

        // Simulate Home press by moving activity to CREATED (stopped) state
        composeTestRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeTestRule.waitForIdle()

        assertThat(AppLockAuthTracker.isAuthed).isFalse()
    }

    @Test
    fun onStop_whenFinishing_doesNotResetIsAuthed() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = true

        val testLifecycleOwner = TestLifecycleOwner(Lifecycle.State.RESUMED)
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalLifecycleOwner provides testLifecycleOwner,
            ) {
                AppLockListPage()
            }
        }
        composeTestRule.waitForIdle()

        // Mock finishing on our context activity so the observer sees it immediately
        doReturn(true).whenever(context as ComponentActivity).isFinishing

        // Trigger ON_STOP on our isolated lifecycle owner
        testLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        composeTestRule.waitForIdle()

        assertThat(AppLockAuthTracker.isAuthed).isTrue()
    }

    @Test
    fun appLockListPage_usesContextUserIdForDeviceSecureCheck() {
        val expectedUserId = 10
        // Mock the context to return a specific user ID
        doReturn(expectedUserId).whenever(context).userId

        // Configure the mock to return true by default, but false for the expected user ID.
        // This ensures the test only passes if the component queries with the correct user ID.
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        whenever(mockKeyguardManager.isDeviceSecure(expectedUserId)).thenReturn(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        // Verifies that the device secure check correctly uses the context's user ID
        // by asserting the observable outcome (activity finishes when the device is insecure).
        assertThat(realActivity.isFinishing).isTrue()
    }

    @Test
    fun appLockListPage_onStart_setsRecentsPrivacy() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        val spyActivity = context as Activity
        val captor = ArgumentCaptor.forClass(TaskDescription::class.java)
        verify(spyActivity, atLeastOnce()).setTaskDescription(captor.capture())

        val expectedBgColor = getColorAttrDefaultColor(realActivity, android.R.attr.colorBackground)
        val customTd = captor.allValues.find { it.backgroundColor == expectedBgColor }
        assertThat(customTd).isNotNull()
        assertThat(customTd!!.statusBarColor).isEqualTo(expectedBgColor)
    }

    @Test
    fun appLockListPage_onDispose_restoresRecentsPrivacy() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        var showPage by mutableStateOf(true)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                if (showPage) {
                    AppLockListPage()
                }
            }
        }
        composeTestRule.waitForIdle()

        showPage = false
        composeTestRule.waitForIdle()

        val spyActivity = context as Activity
        val captor = ArgumentCaptor.forClass(TaskDescription::class.java)
        verify(spyActivity, atLeastOnce()).setTaskDescription(captor.capture())

        val expectedBgColor = getColorAttrDefaultColor(realActivity, android.R.attr.colorBackground)
        val customTd = captor.allValues.find { it.backgroundColor == expectedBgColor }
        assertThat(customTd).isNotNull()
        assertThat(customTd!!.statusBarColor).isEqualTo(expectedBgColor)

        val restoredTd = captor.allValues.last()
        assertThat(restoredTd.backgroundColor).isEqualTo(expectedBgColor)
        assertThat(restoredTd.statusBarColor)
            .isEqualTo(AppLockActivityHelper.NEAR_TRANSPARENT_STATUS_BAR_COLOR)
    }

    @Test
    fun permissionReviewLauncherResult_okWithPackageName_enablesAppLock() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = true

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        val callback = checkNotNull(permissionReviewCallback)
        val resultIntent = Intent().apply { putExtra(Intent.EXTRA_PACKAGE_NAME, TEST_PACKAGE_A) }
        callback.invoke(ActivityResult(Activity.RESULT_OK, resultIntent))

        verify(spyPackageManager).setPackageAppLockEnabled(TEST_PACKAGE_A, /* enabled= */ true)
    }

    @Test
    fun permissionReviewLauncherResult_canceledWithMatchingPackageName_doesNotEnableAppLock() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = true

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        val callback = checkNotNull(permissionReviewCallback)
        val resultIntent = Intent().apply { putExtra(Intent.EXTRA_PACKAGE_NAME, TEST_PACKAGE_A) }
        callback.invoke(ActivityResult(Activity.RESULT_CANCELED, resultIntent))

        verify(spyPackageManager, never()).setPackageAppLockEnabled(any(), any())
    }

    @Test
    fun permissionReviewLauncherResult_canceledWithDifferentPackageName_doesNotEnableAppLock() {
        whenever(mockKeyguardManager.isDeviceSecure(any())).thenReturn(true)
        AppLockAuthTracker.isAuthed = true

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { AppLockListPage() }
        }
        composeTestRule.waitForIdle()

        val callback = checkNotNull(permissionReviewCallback)
        val resultIntent = Intent().apply { putExtra(Intent.EXTRA_PACKAGE_NAME, TEST_PACKAGE_B) }
        callback.invoke(ActivityResult(Activity.RESULT_CANCELED, resultIntent))

        verify(spyPackageManager, never()).setPackageAppLockEnabled(any(), any())
    }

    companion object {
        private const val TEST_PACKAGE_A = "com.test.app.a"
        private const val TEST_PACKAGE_B = "com.test.app.b"
    }
}
