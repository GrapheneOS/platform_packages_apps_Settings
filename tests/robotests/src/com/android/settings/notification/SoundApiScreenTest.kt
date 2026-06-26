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

package com.android.settings.notification

import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.app.admin.DpcAuthority
import android.app.admin.EnforcingAdmin
import android.app.admin.PolicyEnforcementInfo
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.os.UserHandle
import android.os.Vibrator
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.Secure
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.EnterpriseRestrictionException
import com.android.settings.testutils2.HardwareUnsupportedException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowVibrator

@RunWith(AndroidJUnit4::class)
class SoundApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var dpm: DevicePolicyManager

    @Before
    fun setUp() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        dpm = mock()
        whenever(dpm.getEnforcingAdminsForPolicy(any<String>(), anyInt()))
            .thenReturn(PolicyEnforcementInfo(emptyList()))
        context =
            object : ContextWrapper(appContext) {
                override fun getSystemService(name: String): Any? {
                    if (Context.DEVICE_POLICY_SERVICE == name) {
                        return dpm
                    }
                    return super.getSystemService(name)
                }

                override fun createContextAsUser(user: UserHandle, flags: Int): Context {
                    return object : ContextWrapper(appContext) {
                        override fun getUserId(): Int = user.identifier

                        override fun getSystemService(name: String): Any? {
                            if (Context.DEVICE_POLICY_SERVICE == name) {
                                return dpm
                            }
                            return super.getSystemService(name)
                        }
                    }
                }
            }
        Secure.putInt(context.contentResolver, Secure.STATUS_BAR_SHOW_VIBRATE_ICON, 0)
        tester = ApiTester(SoundApiScreen(), context)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @Config(shadows = [ShadowVibrator::class])
    fun get_vibrateIcon_whenHardwareSupported_returnsValueFromSettings() {
        // Hardware supports vibration
        val vibrator = context.getSystemService(Vibrator::class.java)
        shadowOf(vibrator).setHasVibrator(true)

        Secure.putInt(context.contentResolver, Secure.STATUS_BAR_SHOW_VIBRATE_ICON, 1)
        assertThat(tester.get<Boolean>("prf_vibrate_icon_enabled")).isTrue()

        Secure.putInt(context.contentResolver, Secure.STATUS_BAR_SHOW_VIBRATE_ICON, 0)
        assertThat(tester.get<Boolean>("prf_vibrate_icon_enabled")).isFalse()
    }

    @Test
    @Config(shadows = [ShadowVibrator::class])
    fun set_vibrateIcon_whenHardwareSupported_updatesSettings() {
        // Hardware supports vibration
        val vibrator = context.getSystemService(Vibrator::class.java)
        shadowOf(vibrator).setHasVibrator(true)

        tester.set("prf_vibrate_icon_enabled", true)
        assertThat(Secure.getInt(context.contentResolver, Secure.STATUS_BAR_SHOW_VIBRATE_ICON))
            .isEqualTo(1)

        tester.set("prf_vibrate_icon_enabled", false)
        assertThat(Secure.getInt(context.contentResolver, Secure.STATUS_BAR_SHOW_VIBRATE_ICON))
            .isEqualTo(0)
    }

    @Test(expected = HardwareUnsupportedException::class)
    @Config(shadows = [ShadowVibrator::class])
    fun get_vibrateIcon_whenHardwareNotSupported_throwsHardwareUnsupportedException() {
        // Hardware does NOT support vibration
        val vibrator = context.getSystemService(Vibrator::class.java)
        shadowOf(vibrator).setHasVibrator(false)

        tester.get<Boolean>("prf_vibrate_icon_enabled")
    }

    @Test(expected = HardwareUnsupportedException::class)
    @Config(shadows = [ShadowVibrator::class])
    fun set_vibrateIcon_whenHardwareNotSupported_throwsHardwareUnsupportedException() {
        // Hardware does NOT support vibration
        val vibrator = context.getSystemService(Vibrator::class.java)
        shadowOf(vibrator).setHasVibrator(false)

        tester.set("prf_vibrate_icon_enabled", true)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    @Config(shadows = [ShadowVibrator::class])
    fun get_vibrateIcon_restricted_throwsEnterpriseRestrictionException() {
        // Hardware supports vibration
        val vibrator = context.getSystemService(Vibrator::class.java)
        shadowOf(vibrator).setHasVibrator(true)

        val adminComponent = ComponentName("com.android.test", "TestAdminReceiver")
        val enforcingAdmin =
            EnforcingAdmin(
                adminComponent.packageName,
                DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(0),
                adminComponent,
            )
        val info = PolicyEnforcementInfo(listOf(enforcingAdmin))
        whenever(dpm.getEnforcingAdminsForPolicy(DevicePolicyIdentifiers.LOCK_TASK_POLICY, 0))
            .thenReturn(info)
        whenever(dpm.getLockTaskFeatures(adminComponent)).thenReturn(0) // Disable system info

        assertFailsWith<EnterpriseRestrictionException> {
            tester.get<Boolean>("prf_vibrate_icon_enabled")
        }
    }
}
