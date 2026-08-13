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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Handler
import android.os.UserHandle
import android.test.mock.MockPackageManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLaunchButtonTest {

    private lateinit var context: Context
    private lateinit var userPackageManager: PackageManager
    private lateinit var packageInfoPresenter: PackageInfoPresenter
    private lateinit var appLaunchButton: AppLaunchButton

    private var launchIntentToReturn: Intent? = null

    private val app =
        ApplicationInfo().apply {
            packageName = PACKAGE_NAME
            uid = 10000
        }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()

        userPackageManager =
            object : MockPackageManager() {
                override fun getLaunchIntentForPackage(packageName: String): Intent? {
                    if (packageName == PACKAGE_NAME) return launchIntentToReturn
                    return super.getLaunchIntentForPackage(packageName)
                }
            }

        val userContext =
            object : ContextWrapper(context) {
                override fun getPackageManager(): PackageManager = userPackageManager
            }

        val myContext =
            object : ContextWrapper(context) {
                override fun createContextAsUser(user: UserHandle, flags: Int): Context =
                    userContext

                override fun getPackageManager(): PackageManager = userPackageManager

                override fun registerReceiverAsUser(
                    receiver: BroadcastReceiver?,
                    user: UserHandle,
                    filter: IntentFilter,
                    broadcastPermission: String?,
                    scheduler: Handler?,
                ): Intent? {
                    return null
                }
            }

        packageInfoPresenter =
            PackageInfoPresenter(
                context = myContext,
                packageName = PACKAGE_NAME,
                userId = 0,
                coroutineScope = CoroutineScope(Dispatchers.Unconfined),
            )

        appLaunchButton = AppLaunchButton(packageInfoPresenter)
    }

    @Test
    fun getActionButton_launchIntentNull_returnsNull() {
        launchIntentToReturn = null

        val actionButton = appLaunchButton.getActionButton(app)

        assertThat(actionButton).isNull()
    }

    @Test
    fun getActionButton_launchIntentNotNull_returnsActionButton() {
        launchIntentToReturn = Intent()

        val actionButton = appLaunchButton.getActionButton(app)

        assertThat(actionButton).isNotNull()
        assertThat(actionButton?.text).isEqualTo(context.getString(R.string.launch_instant_app))
    }

    private companion object {
        const val PACKAGE_NAME = "com.test.app"
    }
}
