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

package com.android.settings.bluetooth

import android.bluetooth.BluetoothAdapter
import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.android.settings.slices.ShadowSliceBackgroundWorker
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowSliceBackgroundWorker::class])
class BluetoothSwitchSliceWorkerTest {

    private val uri = Uri.parse("content://com.android.settings.slices/test")
    private val contentResolver = mock<ContentResolver>()
    private lateinit var context: Context
    private lateinit var worker: BluetoothSwitchSliceWorker

    @Before
    fun setUp() {
        context = spy(ContextWrapper(ApplicationProvider.getApplicationContext()))
        context.stub { on { contentResolver } doReturn contentResolver }
        worker = BluetoothSwitchSliceWorker(context, uri)
    }

    @Test
    fun onSlicePinnedAndUnpinned_registersAndUnregistersReceiver() {
        worker.onSlicePinned()
        verify(context).registerReceiver(eq(worker.receiver), any(), eq(Context.RECEIVER_EXPORTED))

        worker.onSliceUnpinned()
        verify(context).unregisterReceiver(worker.receiver)
    }

    @Test
    fun onReceive_stateOn_notifiesSliceChange() {
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
            }

        worker.receiver.onReceive(context, intent)

        verify(contentResolver).notifyChange(uri, null)
    }

    @Test
    fun onReceive_stateOff_notifiesSliceChange() {
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF)
            }

        worker.receiver.onReceive(context, intent)

        verify(contentResolver).notifyChange(uri, null)
    }

    @Test
    fun onReceive_turningOn_doesNotNotifySliceChange() {
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_TURNING_ON)
            }

        worker.receiver.onReceive(context, intent)

        verify(contentResolver, never()).notifyChange(uri, null)
    }
}
