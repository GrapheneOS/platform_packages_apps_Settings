/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.network.telephony;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class CellularSecuritySettingsFragmentTest {
    private CellularSecuritySettingsFragment mFragment;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mFragment = spy(new CellularSecuritySettingsFragment());
    }

    @Test
    public void airplaneModeChanged_notifiesPreference() {
        TestPreferenceController testPreferenceController = mock(TestPreferenceController.class);
        when(mFragment.getPreferenceControllersAsList()).thenReturn(
                List.of(testPreferenceController));

        mFragment.notifyAirplaneModeForPreferences(true);

        verify(testPreferenceController).notifyAirplaneModeChanged(true);
    }

    public static class TestPreferenceController extends TelephonyBasePreferenceController {
        public TestPreferenceController(Context context, String prefKey) {
            super(context, prefKey);
        }

        /** do init */
        public void init(int subId) {
            mSubId = subId;
        }

        @Override
        public int getAvailabilityStatus(int subId) {
            return AVAILABLE;
        }
    }
}
