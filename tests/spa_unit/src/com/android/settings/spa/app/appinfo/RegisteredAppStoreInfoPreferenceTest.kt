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

package com.android.settings.spa.app.appinfo

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settingslib.spa.testutils.delay
import com.android.settingslib.spa.testutils.waitUntilExists
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class RegisteredAppStoreInfoPreferenceTest {
    @get:Rule val composeTestRule = createComposeRule()

    private val packageManager: PackageManager = mock()
    private val packageInstaller: PackageInstaller = mock()

    private val context: Context =
        spy(ApplicationProvider.getApplicationContext()) {
            on { packageManager } doReturn packageManager
            doNothing().whenever(mock).startActivity(any())
        }

    @Test
    fun whenRendered_displaysCorrectTitleAndSummary() {
        setContent()

        composeTestRule.waitUntilExists(
            hasText(context.getString(R.string.ras_store_details_title))
        )
        composeTestRule.waitUntilExists(
            hasText(context.getString(R.string.ras_store_details_summary))
        )
    }

    @Test
    fun whenClick_launchesStoreDeveloperUri() {
        val packageInfo = PackageInfo().apply { packageName = PACKAGE_NAME }
        whenever(
                packageManager.getPackageInfo(
                    eq(PACKAGE_NAME),
                    any<PackageManager.PackageInfoFlags>(),
                )
            )
            .thenReturn(packageInfo)
        whenever(packageManager.packageInstaller).thenReturn(packageInstaller)

        val storeInfo: PackageInstaller.RegisteredAppStoreInfo = mock()
        val uri = Uri.parse("https://example.com/store")
        whenever(storeInfo.developerUri).thenReturn(uri)
        whenever(packageInstaller.getRegisteredAppStoreInfo(packageInfo)).thenReturn(storeInfo)

        setContent()
        composeTestRule.delay()

        composeTestRule.onRoot().performClick()
        composeTestRule.delay()

        val intentCaptor = argumentCaptor<Intent>()
        verify(context).startActivity(intentCaptor.capture())

        val intent = intentCaptor.firstValue
        assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(intent.data).isEqualTo(uri)
    }

    @Test
    fun whenStoreInfoNull_preferenceDisabled() {
        val packageInfo = PackageInfo().apply { packageName = PACKAGE_NAME }
        whenever(
                packageManager.getPackageInfo(
                    eq(PACKAGE_NAME),
                    any<PackageManager.PackageInfoFlags>(),
                )
            )
            .thenReturn(packageInfo)
        whenever(packageManager.packageInstaller).thenReturn(packageInstaller)
        whenever(packageInstaller.getRegisteredAppStoreInfo(packageInfo)).thenReturn(null)

        setContent()
        composeTestRule.delay()

        composeTestRule.onRoot().performClick()
        composeTestRule.delay()

        verify(context, never()).startActivity(any())
    }

    @Test
    fun footer_whenRendered_displaysDescription() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) { RegisteredAppStoreFooter() }
        }

        val expectedText =
            if (
                context
                    .getString(com.android.internal.R.string.config_registeredAppStoreHelpUrl)
                    .isNotBlank()
            ) {
                "${context.getString(R.string.ras_store_description_text)}\n\n${context.getString(R.string.ras_store_learn_more_text)}"
            } else {
                context.getString(R.string.ras_store_description_text)
            }
        composeTestRule.waitUntilExists(hasText(expectedText))
    }

    private fun setContent(app: ApplicationInfo = APP) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                RegisteredAppStoreInfoPreference(app)
            }
        }
    }

    private companion object {
        const val PACKAGE_NAME = "package.name"
        const val UID = 123
        val APP =
            ApplicationInfo().apply {
                packageName = PACKAGE_NAME
                uid = UID
            }
    }
}
