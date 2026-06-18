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

package com.android.settings.spa.applock

import android.content.pm.ApplicationInfo
import androidx.lifecycle.Observer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class AppLockControllerTest {

    @JvmField @Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val repository = mock<AppLockRepository>()
    private val app = ApplicationInfo().apply { packageName = "com.test" }
    private lateinit var controller: AppLockController

    @Before
    fun setUp() {
        controller = AppLockController(repository, app)
    }

    @Test
    fun isEnabled_initialValue() {
        app.isAppLockEnabled = true
        controller = AppLockController(repository, app)

        assertThat(controller.isEnabled.value).isTrue()
    }

    @Test
    fun setEnabled_success_updatesValue() {
        app.isAppLockEnabled = false
        whenever(repository.setPackageAppLockEnabled(app, true)).thenReturn(true)
        val observer = mock<Observer<Boolean>>()
        instrumentation.runOnMainSync { controller.isEnabled.observeForever(observer) }

        controller.setEnabled(true)
        instrumentation.waitForIdleSync()

        verify(repository).setPackageAppLockEnabled(app, true)
        assertThat(controller.isEnabled.value).isTrue()
        verify(observer).onChanged(true)

        instrumentation.runOnMainSync { controller.isEnabled.removeObserver(observer) }
    }

    @Test
    fun setEnabled_failure_doesNotUpdateValue() {
        app.isAppLockEnabled = false
        whenever(repository.setPackageAppLockEnabled(app, true)).thenReturn(false)
        val observer = mock<Observer<Boolean>>()
        instrumentation.runOnMainSync { controller.isEnabled.observeForever(observer) }

        controller.setEnabled(true)
        instrumentation.waitForIdleSync()

        verify(repository).setPackageAppLockEnabled(app, true)
        assertThat(controller.isEnabled.value).isFalse()
        verify(observer, never()).onChanged(true)

        instrumentation.runOnMainSync { controller.isEnabled.removeObserver(observer) }
    }

    @Test
    fun isEnabled_observeForever_registersListener() {
        val observer = mock<Observer<Boolean>>()

        instrumentation.runOnMainSync { controller.isEnabled.observeForever(observer) }

        verify(repository).addListener(eq(app.packageName), any())

        instrumentation.runOnMainSync { controller.isEnabled.removeObserver(observer) }

        verify(repository).removeListener(eq(app.packageName), any())
    }

    @Test
    fun onAppLockEnabledChanged_notifiesObserver() {
        val observer = mock<Observer<Boolean>>()
        instrumentation.runOnMainSync { controller.isEnabled.observeForever(observer) }

        val listenerCaptor = argumentCaptor<AppLockRepository.AppLockEnabledChangedListener>()
        verify(repository).addListener(eq(app.packageName), listenerCaptor.capture())

        instrumentation.runOnMainSync { listenerCaptor.firstValue.onAppLockEnabledChanged(true) }
        instrumentation.waitForIdleSync()

        verify(observer).onChanged(true)

        instrumentation.runOnMainSync { controller.isEnabled.removeObserver(observer) }
    }
}
