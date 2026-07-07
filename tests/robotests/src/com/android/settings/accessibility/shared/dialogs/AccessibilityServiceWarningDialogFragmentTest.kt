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

package com.android.settings.accessibility.shared.dialogs

import android.app.settings.SettingsEnums
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentResultListener
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragment
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityDialogUtils.DialogEnums
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment.Companion.RESULT_STATUS_ALLOW
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment.Companion.RESULT_STATUS_DENY
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment.Companion.getResultDialogContext
import com.android.settings.accessibility.shared.dialogs.AccessibilityServiceWarningDialogFragment.Companion.getResultStatus
import com.android.settings.testutils.AccessibilityTestUtils
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowAccessibilityManager
import com.google.android.material.focus.FocusRingDrawable
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Captor
import org.mockito.Mock
import org.mockito.junit.MockitoJUnit
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/** Tests for [AccessibilityServiceWarningDialogFragment] */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class])
class AccessibilityServiceWarningDialogFragmentTest {
    @get:Rule val mockito = MockitoJUnit.rule()
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val requestKey = "requestFromTest"
    private val sourceDialogEnum = DialogEnums.ENABLE_WARNING_FROM_TOGGLE
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dialogButtonBottomCornerRadius by lazy {
        context.resources.getDimension(R.dimen.accessibility_dialog_button_bottom_corner_radius)
    }
    private val shadowAccessibilityManager: ShadowAccessibilityManager =
        Shadow.extract(context.getSystemService(AccessibilityManager::class.java))
    private val fakeComponentName = ComponentName("FakePackage", "StandardA11yService")
    private val serviceInfo =
        AccessibilityTestUtils.createAccessibilityServiceInfo(
            context,
            fakeComponentName,
            /* isAlwaysOnService= */ false,
        )
    private lateinit var fragmentScenario: FragmentScenario<Fragment>
    private lateinit var fragment: Fragment
    @Mock private lateinit var mockFragResultListener: FragmentResultListener
    @Captor lateinit var responseCaptor: ArgumentCaptor<Bundle>

    @Before
    fun setUp() {
        shadowAccessibilityManager.setInstalledAccessibilityServiceList(listOf(serviceInfo))
        fragmentScenario = launchFragment(themeResId = R.style.Theme_Settings_WithFocusRings)
        fragmentScenario.onFragment { frag ->
            fragment = frag
            fragment.childFragmentManager.setFragmentResultListener(
                requestKey,
                fragment,
                mockFragResultListener,
            )
        }
    }

    @After
    fun cleanUp() {
        AccessibilityRepositoryProvider.resetInstanceForTesting()
        fragmentScenario.close()
    }

    @Test
    fun clickAllowButton_replyAllow() {
        getPermissionAllowButton(launchDialog())!!.performClick()

        verify(mockFragResultListener).onFragmentResult(eq(requestKey), responseCaptor.capture())
        val response = responseCaptor.value
        assertThat(getResultStatus(response)).isEqualTo(RESULT_STATUS_ALLOW)
        assertThat(getResultDialogContext(response)).isEqualTo(sourceDialogEnum)
    }

    @Test
    fun clickDeny_replyDeny() {
        getPermissionDenyButton(launchDialog())!!.performClick()

        verify(mockFragResultListener).onFragmentResult(eq(requestKey), responseCaptor.capture())
        val response = responseCaptor.value
        assertThat(getResultStatus(response)).isEqualTo(RESULT_STATUS_DENY)
        assertThat(getResultDialogContext(response)).isEqualTo(sourceDialogEnum)
    }

    @Test
    fun cancelDialog_replyDeny() {
        val alertDialog = launchDialog()
        alertDialog.cancel()

        // Wait for the DialogFragment's onCancel listener to process the event on the main thread
        ShadowLooper.idleMainLooper()

        verify(mockFragResultListener).onFragmentResult(eq(requestKey), responseCaptor.capture())
        val response = responseCaptor.value
        assertThat(getResultStatus(response)).isEqualTo(RESULT_STATUS_DENY)
        assertThat(getResultDialogContext(response)).isEqualTo(sourceDialogEnum)
    }

    @Test
    fun clickUninstallButton_sendUninstallRequest() {
        val alertDialog = launchDialog()
        getUninstallAppButton(alertDialog)!!.performClick()

        verify(mockFragResultListener, never()).onFragmentResult(any(), any())
        val intent =
            Shadows.shadowOf(alertDialog.context as ContextWrapper).peekNextStartedActivity()

        assertThat(intent.action).isEqualTo(Intent.ACTION_UNINSTALL_PACKAGE)
        assertThat(intent.data).isEqualTo(("package:${fakeComponentName.packageName}").toUri())
    }

    @Test
    fun getMetricsCategory() {
        assertThat(AccessibilityServiceWarningDialogFragment().metricsCategory)
            .isEqualTo(SettingsEnums.DIALOG_ACCESSIBILITY_SERVICE_ENABLE)
    }

    @Test
    @EnableFlags("com.android.settingslib.flags.enable_focus_rings")
    fun onCreateDialog_enableFocusRingsEnabled_nonSystemApp_materialRings() {
        setupAccessibilityService(isSystemApp = false)

        val alertDialog = launchDialog()
        val allowButton = getPermissionAllowButton(alertDialog)!!
        val denyButton = getPermissionDenyButton(alertDialog)!!
        val uninstallButton = getUninstallAppButton(alertDialog)!!

        // Verify backgrounds are FocusRingDrawable wrapped inside RippleDrawable
        assertHasFocusRing(allowButton)
        assertHasFocusRing(denyButton)
        assertHasFocusRing(uninstallButton)

        // Verify corner radius
        assertBottomCornerRadius(allowButton, 0f)
        assertBottomCornerRadius(denyButton, 0f)
        assertBottomCornerRadius(uninstallButton, dialogButtonBottomCornerRadius)
    }

    @Test
    @EnableFlags("com.android.settingslib.flags.enable_focus_rings")
    fun onCreateDialog_enableFocusRingsEnabled_systemApp_materialRings() {
        setupAccessibilityService(isSystemApp = true)

        val alertDialog = launchDialog()
        val allowButton = getPermissionAllowButton(alertDialog)!!
        val denyButton = getPermissionDenyButton(alertDialog)!!
        val uninstallButton = getUninstallAppButton(alertDialog)

        // Verify backgrounds are FocusRingDrawable wrapped inside RippleDrawable
        assertHasFocusRing(allowButton)
        assertHasFocusRing(denyButton)
        assertThat(uninstallButton?.visibility).isEqualTo(View.GONE)

        // Verify corner radius (Deny is the bottom button, so it gets the corner radius)
        assertBottomCornerRadius(allowButton, 0f)
        assertBottomCornerRadius(denyButton, dialogButtonBottomCornerRadius)
    }

    @Test
    @DisableFlags("com.android.settingslib.flags.enable_focus_rings")
    fun onCreateDialog_enableFocusRingsDisabled_nonSystemApp_noFocusRings() {
        setupAccessibilityService(isSystemApp = false)

        val alertDialog = launchDialog()
        val allowButton = getPermissionAllowButton(alertDialog)!!
        val denyButton = getPermissionDenyButton(alertDialog)!!
        val uninstallButton = getUninstallAppButton(alertDialog)!!

        assertDoesNotHaveFocusRing(allowButton)
        assertDoesNotHaveFocusRing(denyButton)
        assertDoesNotHaveFocusRing(uninstallButton)
    }

    @Test
    @DisableFlags("com.android.settingslib.flags.enable_focus_rings")
    fun onCreateDialog_enableFocusRingsDisabled_systemApp_noFocusRings() {
        setupAccessibilityService(isSystemApp = true)

        val alertDialog = launchDialog()
        val allowButton = getPermissionAllowButton(alertDialog)!!
        val denyButton = getPermissionDenyButton(alertDialog)!!
        val uninstallButton = getUninstallAppButton(alertDialog)

        assertDoesNotHaveFocusRing(allowButton)
        assertDoesNotHaveFocusRing(denyButton)
        assertThat(uninstallButton?.visibility).isEqualTo(View.GONE)
    }

    private fun setupAccessibilityService(isSystemApp: Boolean) {
        val info =
            AccessibilityTestUtils.createAccessibilityServiceInfo(
                context,
                fakeComponentName,
                /* isAlwaysOnService= */ false,
            )!!
        if (isSystemApp) {
            info.resolveInfo.serviceInfo.applicationInfo.flags =
                info.resolveInfo.serviceInfo.applicationInfo.flags or ApplicationInfo.FLAG_SYSTEM
        }
        shadowAccessibilityManager.setInstalledAccessibilityServiceList(listOf(info))
    }

    private fun assertHasFocusRing(view: View) {
        assertThat(view.background).isInstanceOf(RippleDrawable::class.java)
        val ripple = view.background as RippleDrawable
        assertThat(ripple.getDrawable(0)).isInstanceOf(FocusRingDrawable::class.java)
    }

    private fun assertDoesNotHaveFocusRing(view: View) {
        if (view.background is RippleDrawable) {
            val ripple = view.background as RippleDrawable
            assertThat(ripple.getDrawable(0)).isNotInstanceOf(FocusRingDrawable::class.java)
        }
    }

    private fun getBottomRadiiOf(radius: Float): FloatArray {
        return floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
    }

    private fun assertBottomCornerRadius(view: View, expectedRadiusPx: Float) {
        val ripple = view.background as RippleDrawable
        val mask = ripple.findDrawableByLayerId(android.R.id.mask) as GradientDrawable
        val radii = mask.cornerRadii!!

        assertThat(radii).isNotNull()
        assertThat(radii).hasLength(8)

        assertThat(radii.toList())
            .containsExactlyElementsIn(getBottomRadiiOf(expectedRadiusPx).toList())
            .inOrder()
    }

    private fun launchDialog(): AlertDialog {
        AccessibilityServiceWarningDialogFragment.showDialog(
            fragmentManager = fragment.childFragmentManager,
            componentName = fakeComponentName,
            source = sourceDialogEnum,
            requestKey = requestKey,
        )
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        return ShadowDialog.getLatestDialog() as AlertDialog
    }

    private fun getPermissionAllowButton(alertDialog: AlertDialog): Button? {
        return alertDialog.findViewById(
            com.android.internal.R.id.accessibility_permission_enable_allow_button
        )
    }

    private fun getPermissionDenyButton(alertDialog: AlertDialog): Button? {
        return alertDialog.findViewById(
            com.android.internal.R.id.accessibility_permission_enable_deny_button
        )
    }

    private fun getUninstallAppButton(alertDialog: AlertDialog): Button? {
        return alertDialog.findViewById(
            com.android.internal.R.id.accessibility_permission_enable_uninstall_button
        )
    }
}
