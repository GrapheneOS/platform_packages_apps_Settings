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

package com.android.settings.accessibility.setupwizard.items

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.setupwizard.items.restricted.RestrictedItemTestHelper
import com.android.settings.accessibility.setupwizard.items.restricted.UserManagerPolicy
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager
import com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal
import com.google.android.setupdesign.view.RichTextView
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests for [RestrictedSwitchItem]. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowRestrictedLockUtilsInternal::class, ShadowDevicePolicyManager::class])
class RestrictedSwitchItemTest {

    private val context: Context =
        ApplicationProvider.getApplicationContext<Context>().apply {
            setTheme(com.google.android.setupdesign.R.style.SudThemeGlif_Light)
        }
    private val restrictedSwitchItem: RestrictedSwitchItem = RestrictedSwitchItem(context, null)
    private val rootView: View =
        LayoutInflater.from(context).inflate(restrictedSwitchItem.layoutResource, null)

    @Before
    fun setUp() {
        ShadowRestrictedLockUtilsInternal.reset()
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", false)
        RestrictedItemTestHelper.setHasBaseRestriction("no_config_brightness", false)
    }

    @Test
    fun defaultValue_isEnabled() {
        assertThat(restrictedSwitchItem.isEnabled).isTrue()
        assertThat(restrictedSwitchItem.isRestricted).isFalse()
    }

    @Test
    fun setDisabledByAdmin_switchIsDisabled() {
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", true)
        restrictedSwitchItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        restrictedSwitchItem.syncState(context)

        restrictedSwitchItem.onBindView(rootView)

        val switchView = rootView.findViewById<SwitchCompat>(R.id.sud_items_switch)
        assertThat(restrictedSwitchItem.isEnabled).isFalse()
        assertThat(switchView.isEnabled).isFalse()
    }

    @Test
    fun setDisabledByEcm_switchIsDisabled() {
        restrictedSwitchItem.restrictionPolicy =
            com.android.settings.accessibility.setupwizard.items.restricted.RestrictionPolicy {
                com.android.settings.accessibility.setupwizard.items.restricted.PolicyResult(
                    ecmIntent = android.content.Intent()
                )
            }
        restrictedSwitchItem.syncState(context)

        restrictedSwitchItem.onBindView(rootView)

        val switchView = rootView.findViewById<SwitchCompat>(R.id.sud_items_switch)
        assertThat(restrictedSwitchItem.isEnabled).isFalse()
        assertThat(switchView.isEnabled).isFalse()
    }

    @Test
    fun setHasBaseRestriction_itemIsDisabled() {
        restrictedSwitchItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        RestrictedItemTestHelper.setHasBaseRestriction("no_config_brightness", true)
        restrictedSwitchItem.syncState(context)

        restrictedSwitchItem.onBindView(rootView)

        val switchView = rootView.findViewById<SwitchCompat>(R.id.sud_items_switch)
        assertThat(restrictedSwitchItem.isEnabled).isFalse()
        assertThat(switchView.isEnabled).isFalse()
    }

    @Test
    fun removeRestriction_itemBecomesEnabled() {
        restrictedSwitchItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", true)
        restrictedSwitchItem.syncState(context)

        assertThat(restrictedSwitchItem.isEnabled).isFalse()

        ShadowRestrictedLockUtilsInternal.reset()
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", false)
        RestrictedItemTestHelper.setHasBaseRestriction("no_config_brightness", false)
        restrictedSwitchItem.syncState(context)
        restrictedSwitchItem.onBindView(rootView)

        val switchView = rootView.findViewById<SwitchCompat>(R.id.sud_items_switch)
        assertThat(restrictedSwitchItem.isEnabled).isTrue()
        assertThat(switchView.isEnabled).isTrue()
    }

    @Test
    fun onBindView_restricted_updatesAlphaAndSummary() {
        val testSummary = "Test Summary"
        restrictedSwitchItem.setSummary(testSummary)
        restrictedSwitchItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", true)
        restrictedSwitchItem.useAdminDisabledSummary = true
        restrictedSwitchItem.syncState(context)

        restrictedSwitchItem.onBindView(rootView)

        val titleView = rootView.findViewById<RichTextView>(R.id.sud_items_title)
        val summaryView = rootView.findViewById<RichTextView>(R.id.sud_items_summary)
        assertThat(titleView.alpha).isEqualTo(0.5f)
        assertThat(summaryView.visibility).isEqualTo(View.VISIBLE)
        assertThat(summaryView.text.toString())
            .contains(context.getString(R.string.disabled_by_admin_summary_text))
        assertThat(summaryView.text.toString()).doesNotContain(testSummary)
    }
}
