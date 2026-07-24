/*
 * Copyright 2024 The Android Open Source Project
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

package com.android.settings.development.linuxterminal;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.doReturn;

import android.content.Context;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;

/** Tests {@link LinuxTerminalPreferenceController} */
@RunWith(RobolectricTestRunner.class)
public class LinuxTerminalPreferenceControllerTest {
    @Rule public MockitoRule mMockitoRule = MockitoJUnit.rule();

    @Mock private Context mContext;
    @Mock private LinuxTerminalPreferenceUtils mPreferenceUtils;

    private LinuxTerminalPreferenceController mController;

    @Before
    public void setup() {
        mController = new LinuxTerminalPreferenceController(mContext, mPreferenceUtils);
    }

    @Test
    public void isAvailable_whenUtilsReturnsTrue_returnsTrue() {
        doReturn(true).when(mPreferenceUtils).isAvailable(mContext);

        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_whenUtilsReturnsFalse_returnsFalse() {
        doReturn(false).when(mPreferenceUtils).isAvailable(mContext);

        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void getPreferenceKey_returnsKey() {
        assertThat(mController.getPreferenceKey()).isEqualTo("linux_terminal");
    }
}
