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

package com.android.settings.datetime;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import android.content.res.Configuration;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class DateTimeSettingsTest {

    private DateTimeSettings mSettings;

    @Before
    public void setUp() {
        mSettings = spy(new DateTimeSettings());
    }

    @Test
    public void onConfigurationChanged_viewIsNotNull_clearsFocus() {
        Configuration config = new Configuration();
        View mockView = mock(View.class);
        doReturn(mockView).when(mSettings).getView();

        mSettings.onConfigurationChanged(config);

        verify(mockView).clearFocus();
    }

    @Test
    public void onConfigurationChanged_viewIsNull_doesNotCrash() {
        Configuration config = new Configuration();
        doReturn(null).when(mSettings).getView();

        mSettings.onConfigurationChanged(config);

        verify(mSettings).getView();
    }
}
