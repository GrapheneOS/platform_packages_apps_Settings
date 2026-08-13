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

package com.android.settings.datetime.timezone;

import static com.google.common.truth.Truth.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;

import android.content.Context;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.SearchView;
import android.widget.TextView;

import androidx.fragment.app.FragmentActivity;

import com.android.settings.R;
import com.android.settings.datetime.timezone.model.TimeZoneData;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class BaseTimeZonePickerTest {

    private Context mContext;
    private TestBaseTimeZonePicker mPicker;
    @Mock
    private AccessibilityManager mAccessibilityManager;
    @Mock
    private Menu mMenu;
    @Mock
    private MenuItem mMenuItem;
    @Mock
    private MenuInflater mMenuInflater;
    @Mock
    private SearchView mSearchView;
    @Mock
    private TextView mSearchViewTextView;
    @Mock
    private View mEditFrame;
    private LinearLayout.LayoutParams mEditFrameParams;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getSystemService(AccessibilityManager.class))
                .thenReturn(mAccessibilityManager);

        when(mSearchView.findViewById(com.android.internal.R.id.search_src_text))
                .thenReturn(mSearchViewTextView);

        when(mSearchView.findViewById(com.android.internal.R.id.search_edit_frame))
                .thenReturn(mEditFrame);

        mEditFrameParams = new LinearLayout.LayoutParams(0, 0);
        when(mEditFrame.getLayoutParams()).thenReturn(mEditFrameParams);
    }

    @Test
    public void onCreateOptionsMenu_searchExpanded_touchExplorationEnabled_clearsFocus() {
        mPicker = new TestBaseTimeZonePicker(0, R.string.cancel, true, true);
        mPicker = spy(mPicker);
        when(mPicker.getContext()).thenReturn(mContext);

        when(mMenu.findItem(R.id.time_zone_search_menu)).thenReturn(mMenuItem);
        when(mMenuItem.getActionView()).thenReturn(mSearchView);

        when(mAccessibilityManager.isEnabled()).thenReturn(true);
        when(mAccessibilityManager.isTouchExplorationEnabled()).thenReturn(true);

        mPicker.onCreateOptionsMenu(mMenu, mMenuInflater);

        verify(mSearchView).clearFocus();
    }

    @Test
    public void onCreateOptionsMenu_searchExpanded_touchExplorationDisabled_doesNotClearFocus() {
        mPicker = new TestBaseTimeZonePicker(0, R.string.cancel, true, true);
        mPicker = spy(mPicker);
        when(mPicker.getContext()).thenReturn(mContext);

        when(mMenu.findItem(R.id.time_zone_search_menu)).thenReturn(mMenuItem);
        when(mMenuItem.getActionView()).thenReturn(mSearchView);

        when(mAccessibilityManager.isEnabled()).thenReturn(true);
        when(mAccessibilityManager.isTouchExplorationEnabled()).thenReturn(false);

        mPicker.onCreateOptionsMenu(mMenu, mMenuInflater);

        verify(mSearchView, never()).clearFocus();
    }

    public static class TestBaseTimeZonePicker extends BaseTimeZonePicker {
        protected TestBaseTimeZonePicker(int titleResId, int searchHintResId,
                boolean searchEnabled, boolean defaultExpandSearch) {
            super(titleResId, searchHintResId, searchEnabled, defaultExpandSearch);
        }

        @Override
        public int getMetricsCategory() {
            return 0;
        }

        @Override
        protected BaseTimeZoneAdapter createAdapter(TimeZoneData timeZoneData) {
            return null;
        }
    }
}
