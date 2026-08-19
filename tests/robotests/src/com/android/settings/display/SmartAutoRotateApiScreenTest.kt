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
package com.android.settings.display

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.Manifest.permission.WRITE_SETTINGS
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.hardware.SensorPrivacyManager
import android.os.PowerManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.view.RotationPolicy
import com.android.settings.R
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q2
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q4
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils.shadow.ShadowRotationPolicy
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settings.testutils2.HardwareUnsupportedException
import com.android.settings.testutils2.InvalidPreferenceException
import com.android.settings.testutils2.MissingPermissionException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

// LINT.IfChange
@RunWith(AndroidJUnit4::class)
@Config(
    shadows =
        [
            SettingsShadowResources::class,
            ShadowRotationPolicy::class,
            SmartAutoRotateApiScreenTest.ShadowSensorPrivacyManagerLocal::class,
        ]
)
class SmartAutoRotateApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Implements(SensorPrivacyManager::class)
    class ShadowSensorPrivacyManagerLocal {
        companion object {
            private var isCameraPrivacyEnabled = false

            fun setCameraPrivacyEnabled(enabled: Boolean) {
                isCameraPrivacyEnabled = enabled
            }

            @Implementation
            @JvmStatic
            fun getInstance(context: Context): SensorPrivacyManager {
                val mockManager = mock<SensorPrivacyManager>()
                mockManager.stub {
                    on { isSensorPrivacyEnabled(SensorPrivacyManager.Sensors.CAMERA) } doReturn
                        isCameraPrivacyEnabled
                }
                return mockManager
            }
        }
    }

    private val mockPackageManager = mock<PackageManager>()
    private val baseContext = ApplicationProvider.getApplicationContext<Application>()
    private val context: Context =
        object : ContextWrapper(baseContext) {
            override fun getApplicationContext(): Context = this

            override fun getPackageManager(): PackageManager = mockPackageManager
        }
    private val shadowApplication = shadowOf(baseContext)
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SETTINGS, WRITE_SECURE_SETTINGS)
        SettingsShadowResources.overrideResource(
            R.bool.config_auto_rotate_face_detection_available,
            true,
        )
        val resolvePackage = "com.google.android.as"
        val resolveInfo =
            ResolveInfo().apply {
                serviceInfo =
                    ServiceInfo().apply {
                        packageName = resolvePackage
                        name = "RotationResolverServiceImpl"
                        permission = android.Manifest.permission.BIND_ROTATION_RESOLVER_SERVICE
                    }
            }
        mockPackageManager.stub {
            on { rotationResolverPackageName } doReturn resolvePackage
            on { resolveService(any(), any<Int>()) } doReturn resolveInfo
            on {
                checkPermission(eq(android.Manifest.permission.CAMERA), eq(resolvePackage))
            } doReturn PackageManager.PERMISSION_GRANTED
        }
        RotationPolicy.setRotationLock(context, false, "test")
        ShadowSensorPrivacyManagerLocal.setCameraPrivacyEnabled(false)
        tester = ApiTester(SmartAutoRotateApiScreen(), context)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q2)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getLaunchIntent_isNotNull() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q3)
    fun get_autoRotate_returnsCorrectValue() {
        RotationPolicy.setRotationLock(context, false, "test")
        assertThat(tester.get<Boolean>("prf_auto_rotate_enabled")).isTrue()

        RotationPolicy.setRotationLock(context, true, "test")
        assertThat(tester.get<Boolean>("prf_auto_rotate_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q3)
    fun set_autoRotate_setsCorrectValue() {
        tester.set("prf_auto_rotate_enabled", true)
        assertThat(RotationPolicy.isRotationLocked(context)).isFalse()

        tester.set("prf_auto_rotate_enabled", false)
        assertThat(RotationPolicy.isRotationLocked(context)).isTrue()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q3)
    fun set_autoRotate_missingPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SETTINGS)
        val exception =
            assertFailsWith<MissingPermissionException> {
                tester.set("prf_auto_rotate_enabled", true)
            }
        assertThat(exception.message).contains(WRITE_SETTINGS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun get_faceBasedRotate_returnsCorrectValue() {
        RotationPolicy.setRotationLock(context, false, "test")
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.CAMERA_AUTOROTATE, 1)
        assertThat(tester.get<Boolean>("prf_face_based_auto_rotate_enabled")).isTrue()

        Settings.Secure.putInt(context.contentResolver, Settings.Secure.CAMERA_AUTOROTATE, 0)
        assertThat(tester.get<Boolean>("prf_face_based_auto_rotate_enabled")).isFalse()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_setsCorrectValue() {
        RotationPolicy.setRotationLock(context, false, "test")
        tester.set("prf_face_based_auto_rotate_enabled", true)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.CAMERA_AUTOROTATE,
                    0,
                )
            )
            .isEqualTo(1)

        tester.set("prf_face_based_auto_rotate_enabled", false)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.CAMERA_AUTOROTATE,
                    1,
                )
            )
            .isEqualTo(0)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_missingPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)
        val exception =
            assertFailsWith<MissingPermissionException> {
                tester.set("prf_face_based_auto_rotate_enabled", true)
            }
        assertThat(exception.message).contains(WRITE_SECURE_SETTINGS)
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_hardwareUnsupported_throwsException() {
        SettingsShadowResources.overrideResource(
            R.bool.config_auto_rotate_face_detection_available,
            false,
        )
        val exception =
            assertFailsWith<HardwareUnsupportedException> {
                tester.set("prf_face_based_auto_rotate_enabled", true)
            }
        assertThat(exception.message)
            .contains(
                context.getString(R.string.smart_auto_rotate_precondition_hardware_unsupported)
            )
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_rotationLocked_throwsException() {
        RotationPolicy.setRotationLock(context, true, "test")
        val exception =
            assertFailsWith<InvalidPreferenceException> {
                tester.set("prf_face_based_auto_rotate_enabled", true)
            }
        assertThat(exception.message)
            .contains(context.getString(R.string.smart_auto_rotate_precondition_rotation_locked))
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_batterySaverOn_throwsException() {
        val powerManager = context.getSystemService(PowerManager::class.java)
        shadowOf(powerManager).setIsPowerSaveMode(true)

        val exception =
            assertFailsWith<DisabledByDeviceConfigurationException> {
                tester.set("prf_face_based_auto_rotate_enabled", true)
            }
        assertThat(exception.message)
            .contains(context.getString(R.string.smart_auto_rotate_precondition_battery_saver))
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_cameraPrivacyEnabled_throwsException() {
        ShadowSensorPrivacyManagerLocal.setCameraPrivacyEnabled(true)

        val exception =
            assertFailsWith<DisabledByDeviceConfigurationException> {
                tester.set("prf_face_based_auto_rotate_enabled", true)
            }
        assertThat(exception.message)
            .contains(context.getString(R.string.smart_auto_rotate_precondition_camera_locked))
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q2, FLAG_CATALYST_MIGRATION_26Q4)
    fun set_faceBasedRotate_noPermission_throwsException() {
        mockPackageManager.stub {
            on {
                checkPermission(eq(android.Manifest.permission.CAMERA), eq("com.google.android.as"))
            } doReturn PackageManager.PERMISSION_DENIED
        }
        val exception =
            assertFailsWith<DisabledByDeviceConfigurationException> {
                tester.set("prf_face_based_auto_rotate_enabled", true)
            }
        assertThat(exception.message)
            .contains(context.getString(R.string.smart_auto_rotate_precondition_no_permission))
    }
}
// LINT.ThenChange(SmartAutoRotatePreferenceFragmentTest.java,
// SmartAutoRotatePreferenceControllerTest.java, SmartAutoRotateControllerTest.java)
