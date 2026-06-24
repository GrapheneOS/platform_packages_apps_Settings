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

package com.android.settings.accessibility.setupwizard

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import com.google.android.setupcompat.partnerconfig.PartnerConfigHelper
import com.google.android.setupdesign.R
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Tests for [FragmentTransaction.setSetupWizardTransition] extension function. */
@RunWith(RobolectricTestRunner::class)
class FragmentTransactionExtensionsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val transaction: FragmentTransaction = mock()
    private lateinit var provider: FakePartnerConfigProvider

    @Before
    fun setUp() {
        clearPartnerConfigCache()

        provider =
            Robolectric.setupContentProvider(
                FakePartnerConfigProvider::class.java,
                PartnerConfigHelper.SUW_AUTHORITY,
            )

        transaction.stub {
            on { setCustomAnimations(any(), any(), any(), any()) } doReturn transaction
        }
    }

    @Test
    fun setSetupWizardTransition_withThemeAndDynamicColor_setsSharedXAxisDynamicColor() {
        provider.themeApplied = true
        provider.dynamicColor = true

        transaction.setSetupWizardTransition(context)

        verify(transaction)
            .setCustomAnimations(
                R.anim.shared_x_axis_activity_open_enter_dynamic_color,
                R.anim.shared_x_axis_activity_open_exit,
                R.anim.shared_x_axis_activity_close_enter_dynamic_color,
                R.anim.shared_x_axis_activity_close_exit,
            )
    }

    @Test
    fun setSetupWizardTransition_withThemeOnly_setsSharedXAxis() {
        provider.themeApplied = true
        provider.dynamicColor = false

        transaction.setSetupWizardTransition(context)

        verify(transaction)
            .setCustomAnimations(
                R.anim.shared_x_axis_activity_open_enter,
                R.anim.shared_x_axis_activity_open_exit,
                R.anim.shared_x_axis_activity_close_enter,
                R.anim.shared_x_axis_activity_close_exit,
            )
    }

    @Test
    fun setSetupWizardTransition_withoutTheme_setsFallbackSlideAnimation() {
        provider.themeApplied = false
        provider.dynamicColor = false

        transaction.setSetupWizardTransition(context)

        verify(transaction)
            .setCustomAnimations(
                R.anim.sud_slide_next_in,
                R.anim.sud_slide_next_out,
                R.anim.sud_slide_back_in,
                R.anim.sud_slide_back_out,
            )
    }

    class FakePartnerConfigProvider : ContentProvider() {
        var themeApplied = true
        var dynamicColor = true

        override fun onCreate(): Boolean = true

        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            val bundle = Bundle()
            when (method) {
                PartnerConfigHelper.APPLY_GLIF_THEME_CONTROLLED_TRANSITION_METHOD -> {
                    bundle.putBoolean(
                        PartnerConfigHelper.APPLY_GLIF_THEME_CONTROLLED_TRANSITION_METHOD,
                        themeApplied,
                    )
                }
                PartnerConfigHelper.IS_DYNAMIC_COLOR_ENABLED_METHOD -> {
                    bundle.putBoolean(
                        PartnerConfigHelper.IS_DYNAMIC_COLOR_ENABLED_METHOD,
                        dynamicColor,
                    )
                }
            }
            return bundle
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
            0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }
}
