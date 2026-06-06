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
package com.android.settings.system

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.internal.R
import com.android.settings.flags.Flags
import com.android.settings.system.SystemDashboardApiScreen.Companion.USE_SEARCH_GESTURE_PRESS_HOLD
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.MissingPermissionException
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowApplication

@RunWith(AndroidJUnit4::class)
class SystemDashboardApiScreenTest {
    private var searchAllEntrypointsEnabledDefault = 1
    private lateinit var context: Context
    private lateinit var shadowApplication: ShadowApplication
    private lateinit var tester: ApiTester
    @get:Rule val setFlagsRule = SetFlagsRule()

    @Before
    fun setUp() {
        searchAllEntrypointsEnabledDefault = 1
        context =
            object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
                override fun getResources(): Resources {
                    return object :
                        Resources(
                            baseContext.resources.assets,
                            baseContext.resources.displayMetrics,
                            baseContext.resources.configuration,
                        ) {
                        override fun getBoolean(id: Int): Boolean {
                            if (id == R.bool.config_searchAllEntrypointsEnabledDefault) {
                                return (searchAllEntrypointsEnabledDefault == 1)
                            }
                            return super.getBoolean(id)
                        }
                    }
                }
            }
        tester = ApiTester(SystemDashboardApiScreen(), context)
        shadowApplication = shadowOf(ApplicationProvider.getApplicationContext<Application>())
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
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_hasIntent() {
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getSearchGesturePressHold_default_searchAllEntrypointsEnabled() {
        searchAllEntrypointsEnabledDefault = 1
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.SEARCH_ALL_ENTRYPOINTS_ENABLED,
            null,
        )
        assertThat(tester.get<Boolean>(USE_SEARCH_GESTURE_PRESS_HOLD)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getSearchGesturePressHold_default_searchAllEntrypointsDisabled() {
        searchAllEntrypointsEnabledDefault = 0
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.SEARCH_ALL_ENTRYPOINTS_ENABLED,
            null,
        )
        assertThat(tester.get<Boolean>(USE_SEARCH_GESTURE_PRESS_HOLD)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getSearchGesturePressHold_updatedValues() {
        setSearchGesturePressHoldValue(0)
        assertThat(tester.get<Boolean>(USE_SEARCH_GESTURE_PRESS_HOLD)).isFalse()

        setSearchGesturePressHoldValue(1)
        assertThat(tester.get<Boolean>(USE_SEARCH_GESTURE_PRESS_HOLD)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun set_noPermission_throwsException() {
        shadowApplication.denyPermissions(WRITE_SECURE_SETTINGS)

        assertFailsWith<MissingPermissionException> {
            tester.set(USE_SEARCH_GESTURE_PRESS_HOLD, false)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun setSearchGesturePressHold() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        tester.set(USE_SEARCH_GESTURE_PRESS_HOLD, false)
        assertThat(getSearchGesturePressHoldValue()).isEqualTo(0)

        tester.set(USE_SEARCH_GESTURE_PRESS_HOLD, true)
        assertThat(getSearchGesturePressHoldValue()).isEqualTo(1)
    }

    private fun getSearchGesturePressHoldValue(): Int {
        val onByDefault: Boolean =
            context
                .getResources()
                .getBoolean(com.android.internal.R.bool.config_searchAllEntrypointsEnabledDefault)
        return Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.SEARCH_ALL_ENTRYPOINTS_ENABLED,
            if (onByDefault) 1 else 0,
        )
    }

    private fun setSearchGesturePressHoldValue(value: Int) {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.SEARCH_ALL_ENTRYPOINTS_ENABLED,
            value,
        )
    }
}
