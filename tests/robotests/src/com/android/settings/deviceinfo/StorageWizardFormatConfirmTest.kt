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
 *
 */

package com.android.settings.deviceinfo

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.storage.DiskInfo
import android.os.storage.StorageManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.platform.test.flag.junit.SetFlagsRule.DefaultInitValueType.DEVICE_DEFAULT
import android.text.TextUtils
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentFactory
import androidx.fragment.app.testing.launchFragment
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.flags.Flags.FLAG_ENABLE_UPDATED_FORMAT_CONFIRM
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class StorageWizardFormatConfirmTest {
    @get:Rule val setFlagsRule = SetFlagsRule(DEVICE_DEFAULT)

    private val storageManager: StorageManager = mock()
    private val disk: DiskInfo = mock()

    private lateinit var context: Context

    @Before
    @Throws(Exception::class)
    fun setUp() {
        context = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun getSystemService(name: String): Any? {
                return if (Context.STORAGE_SERVICE == name) storageManager else super.getSystemService(name)
            }
        }

        disk.stub {
            on { shortDescription } doReturn "SD card"
            on { description } doReturn "SanDisk SD card"
        }

        storageManager.stub {
            on { findDiskById("disk_id") } doReturn disk
        }
    }

    @Test
    @DisableFlags(FLAG_ENABLE_UPDATED_FORMAT_CONFIRM)
    fun onCreateDialog_flagDisabled_showsOldString() {
        // Arrange
        val args = run {
            Bundle().apply {
                putString(DiskInfo.EXTRA_DISK_ID, "disk_id")
                putBoolean(StorageWizardBase.EXTRA_FORMAT_PRIVATE, false)
            }
        }

        // Act
        run {
            launchTestFragment(args)
        }

        // Assert
        run {
            val expectedMessage = TextUtils.expandTemplate(
                context.getText(R.string.storage_wizard_format_confirm_v2_body_external),
                "SanDisk SD card",
                "SD card",
                "SD card"
            ).toString()

            onView(withText(expectedMessage)).inRoot(isDialog()).check(matches(isDisplayed()))
        }
    }

    @Test
    @EnableFlags(FLAG_ENABLE_UPDATED_FORMAT_CONFIRM)
    fun onCreateDialog_flagEnabled_showsNewString() {
        // Arrange
        val args = run {
            Bundle().apply {
                putString(DiskInfo.EXTRA_DISK_ID, "disk_id")
                putBoolean(StorageWizardBase.EXTRA_FORMAT_PRIVATE, false)
            }
        }

        // Act
        run {
            launchTestFragment(args)
        }

        // Assert
        run {
            val expectedMessage = TextUtils.expandTemplate(
                context.getText(R.string.storage_wizard_format_confirm_v3_body_external),
                "SanDisk SD card"
            ).toString()

            onView(withText(expectedMessage)).inRoot(isDialog()).check(matches(isDisplayed()))
        }
    }

    private fun launchTestFragment(args: Bundle) {
        launchFragment<TestStorageWizardFormatConfirm>(
            fragmentArgs = args,
            themeResId = R.style.Theme_SubSettings,
            factory = object : FragmentFactory() {
                override fun instantiate(classLoader: ClassLoader, className: String): Fragment {
                    return if (className == TestStorageWizardFormatConfirm::class.java.name) {
                        TestStorageWizardFormatConfirm(storageManager)
                    } else {
                        super.instantiate(classLoader, className)
                    }
                }
            }
        )
        ShadowLooper.idleMainLooper()
    }

    /**
     * A named subclass of StorageWizardFormatConfirm to avoid instantiation errors and allow service mocking.
     */
    class TestStorageWizardFormatConfirm(private val storageManager: StorageManager) : StorageWizardFormatConfirm() {
        // Required for recreation, though factory is used in tests
        constructor() : this(mock())

        override fun getContext(): Context? {
            val base = super.getContext() ?: return null
            return object : ContextWrapper(base) {
                override fun getSystemService(name: String): Any? {
                    return if (name == Context.STORAGE_SERVICE) storageManager else super.getSystemService(name)
                }
            }
        }
    }
}
