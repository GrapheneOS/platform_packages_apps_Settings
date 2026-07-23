/*
 * Copyright 2026 The Android Open Source Project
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

package com.android.settings.development.linuxterminal

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.storage.StorageManager
import android.system.virtualmachine.VirtualMachineManager
import android.system.virtualmachine.VirtualMachineManager.CAPABILITY_NON_PROTECTED_VM
import com.android.settings.development.linuxterminal.LinuxTerminalPreferenceUtils.Companion.MEMORY_MIN_BYTES
import com.android.settings.development.linuxterminal.LinuxTerminalPreferenceUtils.Companion.STORAGE_MIN_BYTES
import com.android.settings.development.linuxterminal.LinuxTerminalPreferenceUtils.Companion.TERMINAL_PACKAGE_NAME_RESID
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.eq
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner

/** Tests [LinuxTerminalPreferenceUtils] */
@RunWith(RobolectricTestRunner::class)
class LinuxTerminalPreferenceUtilsTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var context: Context
    @Mock private lateinit var packageManager: PackageManager
    @Mock private lateinit var storageManager: StorageManager
    @Mock private lateinit var virtualMachineManager: VirtualMachineManager
    @Mock private lateinit var packageInfo: PackageInfo
    private lateinit var applicationInfo: ApplicationInfo

    private lateinit var preferenceUtils: LinuxTerminalPreferenceUtils

    @Before
    fun setup() {
        doReturn(TERMINAL_PACKAGE_NAME).`when`(context).getString(TERMINAL_PACKAGE_NAME_RESID)

        doReturn(packageManager).`when`(context).packageManager
        doReturn(packageInfo)
            .`when`(packageManager)
            .getPackageInfo(eq(TERMINAL_PACKAGE_NAME), anyInt())

        applicationInfo = ApplicationInfo()
        applicationInfo.metaData = Bundle()
        doReturn(applicationInfo)
            .`when`(packageManager)
            .getApplicationInfo(eq(TERMINAL_PACKAGE_NAME), anyInt())

        doReturn(storageManager).`when`(context).getSystemService(StorageManager::class.java)
        doReturn(STORAGE_MIN_BYTES).`when`(storageManager).primaryStorageSize

        doReturn(virtualMachineManager)
            .`when`(context)
            .getSystemService(VirtualMachineManager::class.java)
        doReturn(CAPABILITY_NON_PROTECTED_VM).`when`(virtualMachineManager).capabilities
    }

    @Test
    fun isAvailable_whenMemoryInsufficient_returnsFalse() {
        preferenceUtils = createUtils(MEMORY_MIN_BYTES / 2)

        assertThat(preferenceUtils.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenDeviceStorageInsufficient_returnsFalse() {
        doReturn(STORAGE_MIN_BYTES / 2).`when`(storageManager).primaryStorageSize

        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenVmNotSupported_returnsFalse() {
        doReturn(0).`when`(virtualMachineManager).capabilities

        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenPackageExists_returnsTrue() {
        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isTrue()
    }

    @Test
    fun isAvailable_whenPackageNameIsNull_returnsFalse() {
        doReturn(null).`when`(context).getString(TERMINAL_PACKAGE_NAME_RESID)

        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenAppDoesNotExist_returnsFalse() {
        doThrow(PackageManager.NameNotFoundException())
            .`when`(packageManager)
            .getPackageInfo(eq(TERMINAL_PACKAGE_NAME), anyInt())

        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenPackageExistsAndEnabledByDefault_returnsFalse() {
        applicationInfo.metaData.putBoolean(
            "com.android.virtualization.terminal.ENABLED_BY_DEFAULT",
            true,
        )
        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_whenPackageExistsAndNotEnabledByDefault_returnsTrue() {
        applicationInfo.metaData.putBoolean(
            "com.android.virtualization.terminal.ENABLED_BY_DEFAULT",
            false,
        )
        preferenceUtils = createUtils()

        assertThat(preferenceUtils.isAvailable(context)).isTrue()
    }

    private fun createUtils(totalMemory: Long = MEMORY_MIN_BYTES): LinuxTerminalPreferenceUtils {
        // Override getTotalMemory() because Process.getTotalMemory() returns 0 in Robolectric host
        // tests, but LinuxTerminalPreferenceUtils requires >= 4GB of RAM (MEMORY_MIN_BYTES)
        // to satisfy the hardware capability check.
        return object : LinuxTerminalPreferenceUtils() {
            override fun getTotalMemory(): Long = totalMemory
        }
    }

    private companion object {
        private const val TERMINAL_PACKAGE_NAME = "com.android.virtualization.terminal"
    }
}
