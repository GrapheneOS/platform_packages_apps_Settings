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

package com.android.settings.connecteddevice.associateddevice

import android.companion.CompanionDeviceManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.fragment.app.testing.FragmentScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.FakeFeatureFactory
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AssociationInfoBuilder
import org.robolectric.shadows.ShadowCompanionDeviceManager

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowCompanionDeviceManager::class])
class AssociatedDeviceListFragmentTest {

    @get:Rule val setFlagsRule = SetFlagsRule()
    private var fragScenario: FragmentScenario<AssociatedDeviceListFragment>? = null
    private lateinit var shadowCdm: ShadowCompanionDeviceManager

    @Before
    fun setUp() {
        FakeFeatureFactory.setupForTest()
        val cdm =
            ApplicationProvider.getApplicationContext<android.content.Context>()
                .getSystemService(CompanionDeviceManager::class.java)!!
        shadowCdm = shadowOf(cdm)
    }

    @After
    fun tearDown() {
        fragScenario?.close()
    }

    @Test
    @DisableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun onAttach_flagDisabled_finishesActivity() {
        launchFragment()
        fragScenario!!.onFragment { fragment ->
            assertThat(fragment.activity?.isFinishing).isTrue()
        }
    }

    @Test
    @EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
    fun onAttach_flagEnabled_noTrustedAssociation_finishesActivity() {
        val associationInfo =
            AssociationInfoBuilder.newBuilder().setId(123).setDisplayName("Device").build()
        shadowCdm.addAssociation(associationInfo)

        launchFragment()
        fragScenario!!.onFragment { fragment ->
            assertThat(fragment.activity?.isFinishing).isTrue()
        }
    }

    private fun launchFragment() {
        fragScenario =
            FragmentScenario.launch(
                AssociatedDeviceListFragment::class.java,
                null,
                androidx.appcompat.R.style.Theme_AppCompat,
                null,
            )
    }
}
