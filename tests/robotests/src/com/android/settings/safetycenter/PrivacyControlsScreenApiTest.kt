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

package com.android.settings.safetycenter

import android.app.compat.CompatChanges
import android.content.Context
import android.hardware.SensorPrivacyManager
import android.os.UserHandle
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.safetycenter.SafetyCenterManager
import android.text.ShowSecretsSetting
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.safetycenter.SafetyCenterTestUtils.createEntry
import com.android.settings.safetycenter.SafetyCenterTestUtils.createScData
import com.android.settings.safetycenter.ui.PrivacyControlsScreenApi
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.DisabledByDeviceConfigurationException
import com.android.settings.utils.SensorPrivacyManagerHelper
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSafetyCenterManager
import org.robolectric.util.ReflectionHelpers

@RunWith(AndroidJUnit4::class)
@Config(
    shadows = [
        ShadowSafetyCenterManager::class,
        ShadowCompatChanges::class,
        SettingsShadowResources::class,
    ]
)
class PrivacyControlsScreenApiTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tester = ApiTester(PrivacyControlsScreenApi())
    private lateinit var mockHelper: SensorPrivacyManagerHelper
    private lateinit var shadowSafetyCenterManager: ShadowSafetyCenterManager

    private var originalShowPasswordSetting: String? = null
    private var originalShowPasswordTouchSetting: String? = null
    private var originalShowPasswordPhysicalSetting: String? = null

    @Before
    fun setUp() {
        ShadowCompatChanges.reset()
        SettingsShadowResources.reset()
        mockHelper = mock(SensorPrivacyManagerHelper::class.java)
        ReflectionHelpers.setStaticField(
            SensorPrivacyManagerHelper::class.java,
            "sInstance",
            mockHelper,
        )

        val safetyCenterManager = context.getSystemService(SafetyCenterManager::class.java)!!
        shadowSafetyCenterManager = Shadow.extract(safetyCenterManager)
        shadowSafetyCenterManager.setSafetyCenterEnabled(true)

        // Populate with at least one entry to ensure the screen is considered available
        shadowSafetyCenterManager.setSafetyCenterData(
            createScData(
                entries =
                    listOf(
                        createEntry(
                            id = "default_entry",
                            title = "Default Entry",
                            sourceId = "AndroidHealthConnect",
                        )
                    )
            )
        )

        originalShowPasswordSetting = Settings.System.getString(
            context.contentResolver, Settings.System.TEXT_SHOW_PASSWORD
        )
        originalShowPasswordTouchSetting = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.TEXT_SHOW_PASSWORD_TOUCH
        )
        originalShowPasswordPhysicalSetting = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.TEXT_SHOW_PASSWORD_PHYSICAL
        )
    }

    @After
    fun tearDown() {
        ReflectionHelpers.setStaticField(SensorPrivacyManagerHelper::class.java, "sInstance", null)
        ShadowCompatChanges.reset()
        SettingsShadowResources.reset()

        Settings.System.putString(
            context.contentResolver, Settings.System.TEXT_SHOW_PASSWORD, originalShowPasswordSetting
        )
        Settings.Secure.putString(
            context.contentResolver, Settings.Secure.TEXT_SHOW_PASSWORD_TOUCH, originalShowPasswordTouchSetting
        )
        Settings.Secure.putString(
            context.contentResolver, Settings.Secure.TEXT_SHOW_PASSWORD_PHYSICAL, originalShowPasswordPhysicalSetting
        )
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun getScreen_allFlagsEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2)
    @EnableFlags(Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun getScreen_catalystFlagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun cameraToggle_getAndSet_works() {
        `when`(mockHelper.supportsSensorToggle(SensorPrivacyManager.Sensors.CAMERA))
            .thenReturn(true)
        // isSensorBlocked = false means privacy NOT enabled (toggle ON)
        `when`(mockHelper.isSensorBlocked(sensor = SensorPrivacyManager.Sensors.CAMERA))
            .thenReturn(false)

        assertThat(tester.get<Boolean>("prf_privacy_camera_enabled")).isTrue()

        tester.set("prf_privacy_camera_enabled", false)
        // setting toggle to false means blocking sensor (true)
        verify(mockHelper).setSensorBlocked(SensorPrivacyManager.Sensors.CAMERA, true)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun micToggle_getAndSet_works() {
        `when`(mockHelper.supportsSensorToggle(SensorPrivacyManager.Sensors.MICROPHONE))
            .thenReturn(true)
        // isSensorBlocked = false means privacy NOT enabled (toggle ON)
        `when`(mockHelper.isSensorBlocked(sensor = SensorPrivacyManager.Sensors.MICROPHONE))
            .thenReturn(false)

        assertThat(tester.get<Boolean>("prf_privacy_microphone_enabled")).isTrue()

        tester.set("prf_privacy_microphone_enabled", false)
        // setting toggle to false means blocking sensor (true)
        verify(mockHelper).setSensorBlocked(SensorPrivacyManager.Sensors.MICROPHONE, true)
        `when`(mockHelper.isSensorBlocked(sensor = SensorPrivacyManager.Sensors.MICROPHONE))
            .thenReturn(true)
        assertThat(tester.get<Boolean>("prf_privacy_microphone_enabled")).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun clipboardToggle_getAndSet_works() {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.CLIPBOARD_SHOW_ACCESS_NOTIFICATIONS,
            0,
        )
        assertThat(tester.get<Boolean>("prf_show_clipboard_access_notification_enabled")).isFalse()

        tester.set("prf_show_clipboard_access_notification_enabled", true)
        assertThat(
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.CLIPBOARD_SHOW_ACCESS_NOTIFICATIONS,
                )
            )
            .isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun showPasswordToggle_getAndSet_works() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_password, true)
        Settings.System.putInt(context.contentResolver, Settings.System.TEXT_SHOW_PASSWORD, 0)
        assertThat(tester.get<Boolean>("prf_show_password_enabled")).isFalse()

        tester.set("prf_show_password_enabled", true)
        assertThat(
                Settings.System.getInt(context.contentResolver, Settings.System.TEXT_SHOW_PASSWORD)
            )
            .isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun showPasswordToggle_preconditionFails_whenSplitEnabled() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_password, true)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            true,
        )
        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_show_password_enabled")
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q2, Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI)
    fun showPasswordToggle_preconditionFails_whenConfigDisabled() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_password, false)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            false,
        )
        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_show_password_enabled")
        }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q2,
        Flags.FLAG_CATALYST_MIGRATION_26Q4,
        Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI,
    )
    fun showSecretsTouchToggle_preconditionFails_whenSplitDisabled() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_secrets_touch, true)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            false,
        )
        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_show_secrets_touch_enabled")
        }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q2,
        Flags.FLAG_CATALYST_MIGRATION_26Q4,
        Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI,
    )
    fun showSecretsTouchToggle_preconditionFails_whenConfigDisabled() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_secrets_touch, false)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            true,
        )
        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_show_secrets_touch_enabled")
        }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q2,
        Flags.FLAG_CATALYST_MIGRATION_26Q4,
        Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI,
    )
    fun showSecretsPhysicalToggle_preconditionFails_whenSplitDisabled() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_secrets_physical, true)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            false,
        )
        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_show_secrets_physical_enabled")
        }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q2,
        Flags.FLAG_CATALYST_MIGRATION_26Q4,
        Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI,
    )
    fun showSecretsPhysicalToggle_preconditionFails_whenConfigDisabled() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_secrets_physical, false)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            true,
        )
        assertFailsWith<DisabledByDeviceConfigurationException> {
            tester.get<Boolean>("prf_show_secrets_physical_enabled")
        }
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q2,
        Flags.FLAG_CATALYST_MIGRATION_26Q4,
        Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI,
    )
    fun showSecretsTouchToggle_getAndSet_works() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_secrets_touch, true)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            true,
        )
        ShowSecretsSetting.setShouldShowTouchInput(context, false)
        assertThat(tester.get<Boolean>("prf_show_secrets_touch_enabled")).isFalse()

        tester.set("prf_show_secrets_touch_enabled", true)
        assertThat(ShowSecretsSetting.shouldShowTouchInput(context)).isTrue()
    }

    @Test
    @EnableFlags(
        Flags.FLAG_CATALYST_MIGRATION_26Q2,
        Flags.FLAG_CATALYST_MIGRATION_26Q4,
        Flags.FLAG_ENABLE_SAFETY_CENTER_NEW_UI,
    )
    fun showSecretsPhysicalToggle_getAndSet_works() {
        SettingsShadowResources.overrideResource(R.bool.config_show_show_secrets_physical, true)
        ShadowCompatChanges.setEnabled(
            ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL,
            true,
        )
        ShowSecretsSetting.setShouldShowPhysicalInput(context, false)
        assertThat(tester.get<Boolean>("prf_show_secrets_physical_enabled")).isFalse()

        tester.set("prf_show_secrets_physical_enabled", true)
        assertThat(ShowSecretsSetting.shouldShowPhysicalInput(context)).isTrue()
    }
}

/**
 * Local custom shadow implementation for CompatChanges platform class, as there is
 * no reusable global shadow for it in the settings testutils libraries.
 */
@Implements(CompatChanges::class)
class ShadowCompatChanges {
    companion object {
        private val enabledChanges = mutableSetOf<Long>()

        fun setEnabled(changeId: Long, enabled: Boolean) {
            if (enabled) enabledChanges.add(changeId) else enabledChanges.remove(changeId)
        }

        fun reset() {
            enabledChanges.clear()
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long): Boolean {
            return enabledChanges.contains(changeId)
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long, packageName: String, user: UserHandle): Boolean {
            return enabledChanges.contains(changeId)
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long, user: UserHandle): Boolean {
            return enabledChanges.contains(changeId)
        }

        @JvmStatic
        @Implementation
        fun isChangeEnabled(changeId: Long, packageName: String): Boolean {
            return enabledChanges.contains(changeId)
        }
    }
}
