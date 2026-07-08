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
package com.android.settings.gestures

import android.content.Context
import android.content.ContextWrapper
import android.content.om.IOverlayManager
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.IBinder
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_2BUTTON
import android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_3BUTTON
import android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_GESTURAL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.R
import com.android.settings.flags.Flags
import com.android.settings.network.ShadowServiceManagerExtend
import com.android.settings.testutils2.ApiTester
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.anyString
import org.mockito.Mockito.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations

@RunWith(AndroidJUnit4::class)
class SystemNavigationGestureSettingsApiScreenTest {
    private val pref = "prf_system_navigation_mode_selector"
    private var navBarInteractionMode = 0
    private var overrideNavBarInteractionMode = false
    private lateinit var context: Context
    private lateinit var tester: ApiTester

    @Mock private lateinit var overlayManager: IOverlayManager

    @Mock private lateinit var mockBinder: IBinder

    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        context =
            object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
                override fun getResources(): Resources {
                    return object :
                        Resources(
                            baseContext.resources.assets,
                            baseContext.resources.displayMetrics,
                            baseContext.resources.configuration,
                        ) {
                        override fun getInteger(id: Int): Int {
                            if (
                                overrideNavBarInteractionMode &&
                                    id == R.integer.config_navBarInteractionMode
                            ) {
                                // Allows us to modify this variable and verify the getter is
                                // working.
                                return navBarInteractionMode
                            }
                            return super.getInteger(id)
                        }
                    }
                }

                override fun getPackageManager(): PackageManager {
                    // Return mocked packageManager so isOverlayPackageAvailable() checks return
                    // true.
                    val mockPackageManager = mock(PackageManager::class.java)
                    `when`(mockPackageManager.getPackageInfo(anyString(), anyInt()))
                        .thenReturn(PackageInfo())
                    return mockPackageManager
                }
            }

        // Mocked IOverlayManager needs to be injected so we can confirm if the setter works
        `when`(mockBinder.queryLocalInterface(anyString())).thenReturn(overlayManager)
        ShadowServiceManagerExtend.addService(Context.OVERLAY_SERVICE, mockBinder)

        tester = ApiTester(SystemNavigationGestureSettingsApiScreen(), context)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    fun getSystemNavigationModePref() {
        // Default value is 3 button nav.
        assertThat(tester.get<Int>(pref)).isEqualTo(NAV_BAR_MODE_3BUTTON)

        overrideNavBarInteractionMode = true
        navBarInteractionMode = NAV_BAR_MODE_2BUTTON
        assertThat(tester.get<Int>(pref)).isEqualTo(NAV_BAR_MODE_2BUTTON)

        navBarInteractionMode = NAV_BAR_MODE_GESTURAL
        assertThat(tester.get<Int>(pref)).isEqualTo(NAV_BAR_MODE_GESTURAL)
    }

    @Test
    fun setSystemNavigationModePref() {
        tester.set(pref, NAV_BAR_MODE_2BUTTON)
        verify(overlayManager)
            .setEnabledExclusiveInCategory(
                eq("com.android.internal.systemui.navbar.twobutton"),
                anyInt(),
            )

        tester.set(pref, NAV_BAR_MODE_GESTURAL)
        verify(overlayManager)
            .setEnabledExclusiveInCategory(
                eq("com.android.internal.systemui.navbar.gestural"),
                anyInt(),
            )

        tester.set(pref, NAV_BAR_MODE_3BUTTON)
        verify(overlayManager)
            .setEnabledExclusiveInCategory(
                eq("com.android.internal.systemui.navbar.threebutton"),
                anyInt(),
            )
    }
}
