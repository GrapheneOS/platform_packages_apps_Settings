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

package com.android.settings.network.ethernet

import android.content.Context
import android.net.EthernetManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.connectivity.Flags.FLAG_ETHERNET_SETTINGS
import com.android.settings.flags.Flags.FLAG_CATALYST_MIGRATION_26Q3
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.HardwareUnsupportedException
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFailsWith

@RunWith(AndroidJUnit4::class)
class EthernetScreenTest {
    @get:Rule
    val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        EthernetTrackerImpl.getInstance(context).reset()
        tester = ApiTester(EthernetScreen(), context)
    }

    @After
    fun tearDown() {
        EthernetTrackerImpl.getInstance(context).reset()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, FLAG_ETHERNET_SETTINGS)
    fun getScreen_bothFlagsEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @DisableFlags(FLAG_ETHERNET_SETTINGS)
    fun getScreen_internetSettingsDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3)
    @EnableFlags(FLAG_ETHERNET_SETTINGS)
    fun getScreen_migration26q3Disabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @DisableFlags(FLAG_CATALYST_MIGRATION_26Q3, FLAG_ETHERNET_SETTINGS)
    fun getScreen_bothFlagsDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, FLAG_ETHERNET_SETTINGS)
    fun getLaunchIntent_noEthernetInterface_throwsHardwareUnsupportedException() {
        EthernetTrackerImpl.getInstance(context).onInterfaceStateChanged(
            "eth0", EthernetManager.STATE_ABSENT, 0, null
        )

        val exception = assertFailsWith<HardwareUnsupportedException> {
            tester.getLaunchIntent()
        }
        assertThat(exception.reason).isEqualTo("No Ethernet interface detected")
    }

    @Test
    @EnableFlags(FLAG_CATALYST_MIGRATION_26Q3, FLAG_ETHERNET_SETTINGS)
    fun getLaunchIntent_hasEthernetInterface_returnsIntent() {
        EthernetTrackerImpl.getInstance(context).onInterfaceStateChanged(
            "eth0", EthernetManager.STATE_LINK_UP, 0, null
        )

        val intent = tester.getLaunchIntent()

        assertThat(intent).isNotNull()
        assertThat(intent.action).isEqualTo("com.android.settings.action.LAUNCH_SETTINGS_PAGES")
        assertThat(intent.`package`).isEqualTo("com.android.settings")
        assertThat(intent.getStringExtra("screen_key")).isEqualTo(EthernetScreen.KEY)
    }
}