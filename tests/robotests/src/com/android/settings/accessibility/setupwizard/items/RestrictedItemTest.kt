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

/** Tests for [RestrictedItem]. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowRestrictedLockUtilsInternal::class, ShadowDevicePolicyManager::class])
class RestrictedItemTest {

    private val context: Context =
        ApplicationProvider.getApplicationContext<Context>().apply {
            setTheme(com.google.android.setupdesign.R.style.SudThemeGlif_Light)
        }
    private val restrictedItem: RestrictedItem = RestrictedItem(context, null)
    private val rootView: View =
        LayoutInflater.from(context).inflate(restrictedItem.layoutResource, null)

    @Before
    fun setUp() {
        ShadowRestrictedLockUtilsInternal.reset()
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", false)
        RestrictedItemTestHelper.setHasBaseRestriction("no_config_brightness", false)
    }

    @Test
    fun defaultValue_isEnabled() {
        assertThat(restrictedItem.isEnabled).isTrue()
        assertThat(restrictedItem.isRestricted).isFalse()
    }

    @Test
    fun setDisabled_remainsDisabled() {
        restrictedItem.isEnabled = false

        assertThat(restrictedItem.isEnabled).isFalse()
    }

    @Test
    fun setDisabledByAdmin_itemIsDisabled() {
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", true)

        restrictedItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        restrictedItem.syncState(context)

        assertThat(restrictedItem.isRestricted).isTrue()
        assertThat(restrictedItem.isEnabled).isFalse()
    }

    @Test
    fun setHasBaseRestriction_itemIsDisabled() {
        RestrictedItemTestHelper.setHasBaseRestriction("no_config_brightness", true)

        restrictedItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        restrictedItem.syncState(context)

        assertThat(restrictedItem.isRestricted).isTrue()
        assertThat(restrictedItem.isEnabled).isFalse()
    }

    @Test
    fun setDisabledByEcm_itemIsDisabled() {
        ShadowRestrictedLockUtilsInternal.setEcmRestrictedPkgs("com.android.settings")

        restrictedItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        // UserManagerPolicy currently doesn't check for ECM, only AccessibilityServicePolicy does.
        // But RestrictedItem uses RestrictedDelegate which handles ecmIntent.
        // Here is a test with a mock policy that returns ecmIntent.
        restrictedItem.restrictionPolicy =
            com.android.settings.accessibility.setupwizard.items.restricted.RestrictionPolicy {
                com.android.settings.accessibility.setupwizard.items.restricted.PolicyResult(
                    ecmIntent = android.content.Intent()
                )
            }
        restrictedItem.syncState(context)

        assertThat(restrictedItem.isRestricted).isTrue()
        assertThat(restrictedItem.isEnabled).isFalse()
    }

    @Test
    fun removeRestriction_itemBecomesEnabled() {
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", true)
        restrictedItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        restrictedItem.syncState(context)
        assertThat(restrictedItem.isEnabled).isFalse()

        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", false)
        restrictedItem.syncState(context)

        assertThat(restrictedItem.isRestricted).isFalse()
        assertThat(restrictedItem.isEnabled).isTrue()
    }

    @Test
    fun onBindView_restricted_updatesAlphaAndSummary() {
        RestrictedItemTestHelper.setRestrictedByAdmin("no_config_brightness", true)
        restrictedItem.restrictionPolicy = UserManagerPolicy("no_config_brightness")
        restrictedItem.syncState(context)
        restrictedItem.useAdminDisabledSummary = true

        restrictedItem.onBindView(rootView)

        val titleView = rootView.findViewById<RichTextView>(R.id.sud_items_title)
        val summaryView = rootView.findViewById<RichTextView>(R.id.sud_items_summary)
        assertThat(titleView.alpha).isEqualTo(0.5f)
        assertThat(summaryView.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun onBindView_notRestricted_normalAlpha() {
        restrictedItem.isEnabled = true

        restrictedItem.onBindView(rootView)

        val titleView = rootView.findViewById<RichTextView>(R.id.sud_items_title)
        assertThat(titleView.alpha).isEqualTo(1.0f)
    }
}
