/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.accessibility;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.fragment.app.FragmentActivity;
import androidx.preference.PreferenceViewHolder;
import androidx.viewpager.widget.ViewPager;

import com.android.settings.R;
import com.android.settings.accessibility.shared.utils.PreviewPagerViewModel;
import com.android.settings.display.PreviewPagerAdapter;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

/**
 * Tests for {@link TextReadingPreviewPreference}.
 */
@RunWith(RobolectricTestRunner.class)
public class TextReadingPreviewPreferenceTest {
    private FragmentActivity mActivity;
    private TextReadingPreviewPreference mTextReadingPreviewPreference;
    private PreferenceViewHolder mHolder;
    private ViewPager mViewPager;
    private PreviewPagerAdapter mPreviewPagerAdapter;
    private int mPreviewSampleCount;

    @Before
    public void setUp() {
        mActivity = Robolectric.setupActivity(FragmentActivity.class);
        final Context context = mActivity;
        final int[] previewSamples = getPreviewSampleLayouts(context);
        mPreviewSampleCount = previewSamples.length;
        final Configuration[] configurations = createConfigurations(mPreviewSampleCount);
        mTextReadingPreviewPreference = new TextReadingPreviewPreference(context);
        mPreviewPagerAdapter =
                spy(new PreviewPagerAdapter(context, /* isLayoutRtl= */ false,
                        previewSamples, configurations));
        final LayoutInflater inflater = LayoutInflater.from(context);
        final View view =
                inflater.inflate(mTextReadingPreviewPreference.getLayoutResource(),
                        new LinearLayout(context), false);
        mHolder = PreferenceViewHolder.createInstanceForTests(view);
        mViewPager = view.findViewById(R.id.preview_pager);
    }

    @Test
    public void setPreviewerAdapter_success() {
        mTextReadingPreviewPreference.setPreviewAdapter(mPreviewPagerAdapter);
        mTextReadingPreviewPreference.onBindViewHolder(mHolder);

        assertThat(mViewPager.getAdapter()).isEqualTo(mPreviewPagerAdapter);
        assertThat(mViewPager.getCurrentItem()).isEqualTo(0);
    }

    @Test
    public void onBindViewHolder_inRtl_defaultsToLastPage() {
        Configuration config = new Configuration(mActivity.getResources().getConfiguration());
        config.setLayoutDirection(new java.util.Locale("ar"));
        Resources resources = mActivity.getResources();
        resources.updateConfiguration(config, resources.getDisplayMetrics());

        mTextReadingPreviewPreference.setPreviewAdapter(mPreviewPagerAdapter);
        mTextReadingPreviewPreference.onBindViewHolder(mHolder);

        assertThat(mViewPager.getCurrentItem()).isEqualTo(mPreviewSampleCount - 1);
    }

    @Test
    public void onBindViewHolder_withStateKey_restoresIndexFromViewModel() {
        PreviewPagerViewModel viewModel = PreviewPagerViewModel.get(mActivity);
        assertThat(viewModel).isNotNull();
        viewModel.setPageIndex("TextReadingPreviewPreference", 2);

        mTextReadingPreviewPreference.setPreviewAdapter(mPreviewPagerAdapter);
        mTextReadingPreviewPreference.onBindViewHolder(mHolder);

        assertThat(mViewPager.getCurrentItem()).isEqualTo(2);
    }

    @Test(expected = NullPointerException.class)
    public void updatePagerWithoutPreviewAdapter_throwNPE() {
        final int index = mPreviewSampleCount - 1;

        mTextReadingPreviewPreference.notifyPreviewPagerChanged(index);
    }

    @Test
    public void notifyPreviewPager_setPreviewLayer() {
        // The preview pager cannot switch page if there is only one preview layout, so skip the
        // test if so
        Assume.assumeTrue(mPreviewSampleCount > 1);

        final int index = mPreviewSampleCount - 1;
        mTextReadingPreviewPreference.setPreviewAdapter(mPreviewPagerAdapter);
        mTextReadingPreviewPreference.onBindViewHolder(mHolder);

        mTextReadingPreviewPreference.notifyPreviewPagerChanged(index);

        verify(mPreviewPagerAdapter).setPreviewLayer(eq(index), anyInt(), anyInt(), anyBoolean());
    }

    @Test
    public void adjustPaddings_setMinPaddingsLessThanXMLValue_paddingsNotIncreased() {
        // get the default xml padding value
        mTextReadingPreviewPreference.onBindViewHolder(mHolder);
        final FrameLayout previewLayout = (FrameLayout) mHolder.itemView;
        final LinearLayout backgroundView = previewLayout.findViewById(R.id.preview_background);

        final int currentLayoutPaddingStart = previewLayout.getPaddingStart();
        final int currentBackgroundPaddingStart = backgroundView.getPaddingStart();
        mTextReadingPreviewPreference.setLayoutMinHorizontalPadding(
                currentLayoutPaddingStart - 10);
        mTextReadingPreviewPreference.setBackgroundMinHorizontalPadding(
                currentBackgroundPaddingStart - 10);
        mTextReadingPreviewPreference.adjustPaddings(previewLayout, backgroundView);

        assertThat(previewLayout.getPaddingStart()).isEqualTo(currentLayoutPaddingStart);
        assertThat(backgroundView.getPaddingStart()).isEqualTo(currentBackgroundPaddingStart);
    }

    @Test
    public void adjustPaddings_setMinPaddingsLargerThanXMLValue_paddingsIncreased() {
        // get the default xml padding value
        mTextReadingPreviewPreference.onBindViewHolder(mHolder);
        final FrameLayout previewLayout = (FrameLayout) mHolder.itemView;
        final LinearLayout backgroundView = previewLayout.findViewById(R.id.preview_background);

        final int currentLayoutPaddingStart = previewLayout.getPaddingStart();
        final int currentBackgroundPaddingStart = backgroundView.getPaddingStart();
        mTextReadingPreviewPreference.setLayoutMinHorizontalPadding(
                currentLayoutPaddingStart + 10);
        mTextReadingPreviewPreference.setBackgroundMinHorizontalPadding(
                currentBackgroundPaddingStart + 10);
        mTextReadingPreviewPreference.adjustPaddings(previewLayout, backgroundView);

        assertThat(previewLayout.getPaddingStart()).isEqualTo(currentLayoutPaddingStart + 10);
        assertThat(backgroundView.getPaddingStart()).isEqualTo(currentBackgroundPaddingStart + 10);
    }

    private static Configuration[] createConfigurations(int count) {
        final Configuration[] configurations = new Configuration[count];
        for (int i = 0; i < count; i++) {
            configurations[i] = new Configuration();
        }

        return configurations;
    }

    private static int[] getPreviewSampleLayouts(Context context) {
        TypedArray previews = context.getResources().obtainTypedArray(
                R.array.config_text_reading_preview_samples);
        int previewCount = previews.length();
        int[] previewSamples = new int[previewCount];
        for (int i = 0; i < previewCount; i++) {
            previewSamples[i] = previews.getResourceId(i, R.layout.screen_zoom_preview_1);
        }
        previews.recycle();
        return previewSamples;
    }
}
