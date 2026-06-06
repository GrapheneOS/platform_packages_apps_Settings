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

package com.android.settings.spa.app.specialaccess

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.hardware.hid.HidDevicePermission
import android.hardware.hid.HidManager
import android.hardware.hid.IHidManager
import android.platform.test.annotations.RequiresFlagsEnabled
import android.platform.test.flag.junit.DeviceFlagsValueProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settingslib.spa.widget.preference.SwitchPreference
import com.android.settingslib.spaprivileged.model.app.IAppOpsPermissionController
import com.android.settingslib.spaprivileged.template.app.AppOpPermissionRecord
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations

@RunWith(AndroidJUnit4::class)
@RequiresFlagsEnabled(com.android.hardware.input.Flags.FLAG_HID_API)
class HidAccessTest {

    @get:Rule val composeTestRule = createComposeRule()
    @get:Rule val checkFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule()

    private lateinit var context: Context
    private lateinit var model: HidAccessListModel
    private lateinit var hidManager: HidManager

    @Mock private lateinit var hidService: IHidManager

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = spy(ApplicationProvider.getApplicationContext<Context>())

        // Instantiate a real HidManager using the test constructor, passing the mock AIDL service
        hidManager = HidManager(context, hidService)

        // Mock Context name-based and class-based system service queries
        doReturn(hidManager).`when`(context).getSystemService(Context.HID_SERVICE)
        doReturn(Context.HID_SERVICE).`when`(context).getSystemServiceName(HidManager::class.java)

        model = HidAccessListModel(context)
    }

    @Test
    fun testModelMetadata() {
        // Verify that the list model binds the correct AppOp and permission constants
        assertEquals(AppOpsManager.OP_ACCESS_HID, model.appOps.op)
        assertTrue(model.appOps.setModeByUid)
        assertEquals(Manifest.permission.ACCESS_HID, model.permission)
    }

    @Test
    fun testIsChangeable() {
        val appInfo =
            ApplicationInfo().apply {
                packageName = "com.test.targetapp"
                uid = 12345
            }
        val record =
            AppOpPermissionRecord(
                app = appInfo,
                hasRequestBroaderPermission = false,
                hasRequestPermission = true,
                appOpsPermissionController = mock(IAppOpsPermissionController::class.java),
            )

        // Verify that settings are changeable for user-installed applications
        assertTrue(model.isChangeable(record))
    }

    @Test
    fun testSetAllowedDispatchesToController() {
        val appInfo =
            ApplicationInfo().apply {
                packageName = "com.test.targetapp"
                uid = 12345
            }
        val controller = mock(IAppOpsPermissionController::class.java)
        val record =
            AppOpPermissionRecord(
                app = appInfo,
                hasRequestBroaderPermission = false,
                hasRequestPermission = true,
                appOpsPermissionController = controller,
            )

        // Verify that calling setAllowed dispatches the correct state change to AppOps controller
        model.setAllowed(record, true)
        verify(controller).setAllowed(true)
    }

    @Test
    fun testExtraSwitchPreferenceModelsDisplaysAndTogglesDevicePermission() {
        val perm =
            HidDevicePermission().apply {
                packageName = "com.test.targetapp"
                deviceKey = "USB:1234:5678:"
                deviceName = "Test Buttonpad"
            }
        doReturn(listOf(perm)).`when`(hidService).getGrantedPermissions("com.test.targetapp")

        val appInfo =
            ApplicationInfo().apply {
                packageName = "com.test.targetapp"
                uid = 12345
            }
        val controller = mock(IAppOpsPermissionController::class.java)
        doReturn(flowOf(true)).`when`(controller).isAllowedFlow

        val record =
            AppOpPermissionRecord(
                app = appInfo,
                hasRequestBroaderPermission = false,
                hasRequestPermission = true,
                appOpsPermissionController = controller,
            )

        composeTestRule.setContent {
            val extraSwitches = model.extraSwitchPreferenceModels(record)
            for (switchModel in extraSwitches) {
                SwitchPreference(switchModel)
            }
        }

        // Verify initial state is displayed and turned on
        composeTestRule.onNodeWithText("Test Buttonpad").assertIsDisplayed().assertIsOn()

        // Perform toggle off click and verify UI state and system service update
        composeTestRule.onNodeWithText("Test Buttonpad").performClick()
        composeTestRule.onNodeWithText("Test Buttonpad").assertIsOff()
        verify(hidService).updatePermission(perm, false)
    }
}
