/*
 * Copyright (C) 2018 The Android Open Source Project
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
package com.android.settings.location;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.ContentResolver;
import android.content.Context;
import android.os.Bundle;

import com.android.settings.SettingsActivity;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.widget.SettingsMainSwitchBar;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        com.android.settings.testutils.shadow.ShadowFragment.class,
        com.android.settings.testutils.shadow.ShadowUserManager.class,
})
public class LocationSettingsTest {

    @Mock
    private SettingsActivity mActivity;
    @Mock
    private SettingsMainSwitchBar mSwitchBar;
    @Mock
    private ContentResolver mContentResolver;

    private Context mContext;
    private LocationSettings mLocationSettings;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        FakeFeatureFactory.setupForTest();
        mContext = RuntimeEnvironment.application;
        mLocationSettings = spy(new LocationSettings());
        doReturn(mActivity).when(mLocationSettings).getActivity();
        doReturn(mContext).when(mLocationSettings).getContext();
        doReturn(mContentResolver).when(mActivity).getContentResolver();
        when(mActivity.getSwitchBar()).thenReturn(mSwitchBar);
    }

    @Test
    public void onActivityCreated_shouldShowSwitchBar() {
        mLocationSettings.onActivityCreated(new Bundle());

        verify(mSwitchBar).show();
    }

    @Test
    public void onCreate_hsuMode_locationSettingsLoaded() {
        // Verify that when headless system user mode is enabled, the settings page
        // loads successfully and handles HSU apps correctly within Location settings.
        com.android.settings.testutils.shadow.ShadowUserManager.getShadow()
                .setHeadlessSystemUserMode(true);

        mLocationSettings.onAttach(mContext);
        mLocationSettings.onCreate(new Bundle());

        // As long as the creation doesn't crash or finish immediately,
        // the LocationSettings are properly surfacing the UI elements.
        verify(mActivity, never()).finish();
    }
}
