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

package com.android.settings.development;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class VerboseVendorLoggingBootReceiverTest {

    @Mock
    private EnableVerboseVendorLoggingPreferenceController mController;

    private Context mContext;
    private VerboseVendorLoggingBootReceiver mReceiver;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);

        mReceiver = spy(new VerboseVendorLoggingBootReceiver());
        doReturn(mController).when(mReceiver).createPreferenceController(any());
    }

    @Test
    public void onReceive_bootCompleted_callsSyncStateOnBoot() {
        Intent intent = new Intent(Intent.ACTION_BOOT_COMPLETED);
        mReceiver.onReceive(mContext, intent);

        verify(mController, timeout(2000)).syncStateOnBoot();
    }

    @Test
    public void onReceive_otherAction_doesNotSyncStateOnBoot() {
        Intent intent = new Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        mReceiver.onReceive(mContext, intent);

        verify(mController, never()).syncStateOnBoot();
    }

    @Test
    public void onReceive_nullIntent_doesNotSyncStateOnBoot() {
        mReceiver.onReceive(mContext, null);

        verify(mController, never()).syncStateOnBoot();
    }

    @Test
    public void onReceive_secondaryUser_doesNotSyncStateOnBoot() {
        UserHandle secondaryUser = mock(UserHandle.class);
        when(secondaryUser.isSystem()).thenReturn(false);
        doReturn(secondaryUser).when(mContext).getUser();

        Intent intent = new Intent(Intent.ACTION_BOOT_COMPLETED);
        mReceiver.onReceive(mContext, intent);

        verify(mController, never()).syncStateOnBoot();
    }
}
