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

package com.android.settings.search;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Intent;

import com.android.settings.SettingsApplication;
import com.android.settings.homepage.SettingsHomepageActivity;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowActivityEmbeddingUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowActivityEmbeddingUtils.class})
public class SearchResultTrampolineTest {

    private FakeFeatureFactory mFeatureFactory;

    @Before
    public void setUp() {
        mFeatureFactory = FakeFeatureFactory.setupForTest();
    }

    @After
    public void tearDown() {
        ShadowActivityEmbeddingUtils.reset();
    }

    @Test
    public void onCreate_searchInPrimaryPaneEnabled_startsIntentFromHomeActivity() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        doNothing().when(mFeatureFactory.searchFeatureProvider)
                .verifyLaunchSearchResultPageCaller(any(), any());
        doReturn(null).when(mFeatureFactory.searchFeatureProvider)
                .getSettingsIntelligencePkgName(any());
        Intent intent = new Intent("com.android.settings.SEARCH_RESULT_TRAMPOLINE");
        intent.putExtra(com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT,
                "dummy_fragment");
        SettingsApplication app = (SettingsApplication) RuntimeEnvironment.application;
        SettingsHomepageActivity homeActivity = mock(SettingsHomepageActivity.class);
        app.setHomeActivity(homeActivity);
        ActivityController<SearchResultTrampoline> controller =
                Robolectric.buildActivity(SearchResultTrampoline.class, intent);

        controller.create();

        ArgumentCaptor<Intent> captor = ArgumentCaptor.forClass(Intent.class);
        verify(homeActivity).startActivity(captor.capture());
        assertThat(captor.getValue().getAction())
                .isEqualTo("com.android.settings.SEARCH_RESULT_TRAMPOLINE");
    }

    @Test
    public void onCreate_multipleTasks_startsIntentFromMatchingTaskHomeActivity() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        doNothing().when(mFeatureFactory.searchFeatureProvider)
                .verifyLaunchSearchResultPageCaller(any(), any());
        doReturn(null).when(mFeatureFactory.searchFeatureProvider)
                .getSettingsIntelligencePkgName(any());
        Intent intent = new Intent("com.android.settings.SEARCH_RESULT_TRAMPOLINE");
        intent.putExtra(com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT,
                "dummy_fragment");
        SettingsApplication app = (SettingsApplication) RuntimeEnvironment.application;
        SettingsHomepageActivity homeActivityTask1 = mock(SettingsHomepageActivity.class);
        when(homeActivityTask1.getTaskId()).thenReturn(10);
        SettingsHomepageActivity homeActivityTask2 = mock(SettingsHomepageActivity.class);
        when(homeActivityTask2.getTaskId()).thenReturn(20);
        app.setHomeActivity(homeActivityTask1);
        app.setHomeActivity(homeActivityTask2);
        SearchResultTrampoline trampoline =
                Robolectric.buildActivity(SearchResultTrampoline.class, intent).get();
        SearchResultTrampoline spyTrampoline = spy(trampoline);
        doReturn(10).when(spyTrampoline).getTaskId();

        spyTrampoline.onCreate(null);

        verify(homeActivityTask1).startActivity(any());
        verify(homeActivityTask2, never()).startActivity(any());
    }
}
