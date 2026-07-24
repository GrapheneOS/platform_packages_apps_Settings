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
import android.content.pm.PackageManager
import android.os.Process
import android.os.storage.StorageManager
import android.system.virtualmachine.VirtualMachineManager
import android.system.virtualmachine.VirtualMachineManager.CAPABILITY_NON_PROTECTED_VM
import android.util.DataUnit
import androidx.annotation.VisibleForTesting
import com.android.settings.R

/** Utility class for Linux Terminal preference availability. */
open class LinuxTerminalPreferenceUtils @VisibleForTesting protected constructor() {

    /** Whether or not the Linux terminal setting is available. */
    open fun isAvailable(context: Context): Boolean {
        // If the terminal app is enabled by default, there is no need to expose the option.
        return isCapable(context) && !isEnabledByDefault(context)
    }

    private fun isCapable(context: Context): Boolean {
        // Check build flag RELEASE_AVF_SUPPORT_CUSTOM_VM_WITH_PARAVIRTUALIZED_DEVICES indirectly
        // by checking whether the terminal app is installed.
        // TODO(b/343795511): Add explicit check for the flag when it's accessible from Java code.
        val packageName: String? = context.getString(TERMINAL_PACKAGE_NAME_RESID)
        if (!isPackageInstalled(context.packageManager, packageName)) {
            return false
        }

        val storageManager = context.getSystemService(StorageManager::class.java)
        val virtualMachineManager = context.getSystemService(VirtualMachineManager::class.java)

        return getTotalMemory() >= MEMORY_MIN_BYTES &&
            storageManager != null &&
            storageManager.primaryStorageSize >= STORAGE_MIN_BYTES &&
            virtualMachineManager != null &&
            (virtualMachineManager.capabilities and CAPABILITY_NON_PROTECTED_VM) != 0
    }

    private fun isEnabledByDefault(context: Context): Boolean {
        val packageName: String? = context.getString(TERMINAL_PACKAGE_NAME_RESID)
        if (packageName.isNullOrEmpty()) {
            return false
        }
        return try {
            val pm = context.packageManager ?: return false
            val appInfo = pm.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            appInfo?.metaData?.getBoolean(METADATA_KEY_ENABLED_BY_DEFAULT, false) ?: false
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun isPackageInstalled(manager: PackageManager?, packageName: String?): Boolean {
        if (manager == null || packageName.isNullOrEmpty()) {
            return false
        }
        return try {
            manager.getPackageInfo(
                packageName,
                PackageManager.MATCH_ALL or PackageManager.MATCH_DISABLED_COMPONENTS,
            ) != null
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    @VisibleForTesting
    open fun getTotalMemory(): Long {
        return Process.getTotalMemory()
    }

    companion object {
        @JvmField
        @VisibleForTesting
        val TERMINAL_PACKAGE_NAME_RESID: Int = R.string.config_linux_terminal_app_package_name

        @JvmField
        @VisibleForTesting
        val MEMORY_MIN_BYTES: Long = DataUnit.GIGABYTES.toBytes(4) // 4_000_000_000

        @JvmField
        @VisibleForTesting
        val STORAGE_MIN_BYTES: Long = DataUnit.GIGABYTES.toBytes(16) // 16_000_000_000

        private const val METADATA_KEY_ENABLED_BY_DEFAULT =
            "com.android.virtualization.terminal.ENABLED_BY_DEFAULT"

        private val sInstance = LinuxTerminalPreferenceUtils()

        /** Returns the singleton instance of [LinuxTerminalPreferenceUtils]. */
        @JvmStatic fun getInstance(): LinuxTerminalPreferenceUtils = sInstance
    }
}
