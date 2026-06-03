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

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;
import androidx.viewpager.widget.ViewPager;

import com.android.internal.annotations.VisibleForTesting;
import com.android.internal.util.Preconditions;
import com.android.settings.R;
import com.android.settings.accessibility.shared.utils.PreviewPagerController;
import com.android.settings.accessibility.shared.utils.PreviewPagerViewModel;
import com.android.settings.accessibility.shared.utils.SetupWizardUtilKt;
import com.android.settings.display.PreviewPagerAdapter;
import com.android.settings.widget.DotsPageIndicator;
import com.android.settings.widget.FocusIndicatorDrawable;
import com.android.settingslib.widget.GroupSectionDividerMixin;

import java.lang.ref.WeakReference;

/**
 * A {@link Preference} that could show the preview related to the text and reading options.
 */
public class TextReadingPreviewPreference extends Preference implements GroupSectionDividerMixin {

    private static final int FOCUS_INDICATOR_VERTICAL_PADDING_ADJUSTMENT_DP = 2;
    private static final int FOCUS_INDICATOR_CORNER_RADIUS_DP = 2;

    private final String mStateKey = getClass().getSimpleName();
    private int mLastLayerIndex;
    private PreviewPagerAdapter mPreviewAdapter;
    private WeakReference<PreviewPagerController> mControllerRef;

    private int mLayoutMinHorizontalPadding = 0;
    private int mBackgroundMinHorizontalPadding = 0;

    TextReadingPreviewPreference(Context context) {
        super(context);
        init();
    }

    public TextReadingPreviewPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    TextReadingPreviewPreference(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    TextReadingPreviewPreference(Context context, AttributeSet attrs, int defStyleAttr,
            int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        init();
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);

        FrameLayout previewLayout = (FrameLayout) holder.itemView;
        LinearLayout backgroundView = previewLayout.findViewById(R.id.preview_background);
        adjustPaddings(previewLayout, backgroundView);

        ViewPager viewPager = (ViewPager) holder.findViewById(R.id.preview_pager);
        DotsPageIndicator pageIndicator =
                (DotsPageIndicator) holder.findViewById(R.id.page_indicator);
        updateAdapterIfNeeded(viewPager, mPreviewAdapter);

        ImageButton leftButton = previewLayout.findViewById(R.id.preview_left_button);
        ImageButton rightButton = previewLayout.findViewById(R.id.preview_right_button);

        if (SetupWizardUtilKt.shouldShowFocusRingsInSuw(getContext())) {
            // These changes add the focus ring indicator to the "previous" and "next" buttons of
            // the text reading preview container.
            if (leftButton != null) {
                leftButton.setForeground(
                        new FocusIndicatorDrawable.Builder(getContext())
                                .withVerticalPaddingAdjustment(
                                        FOCUS_INDICATOR_VERTICAL_PADDING_ADJUSTMENT_DP)
                                .withCornerRadius(FOCUS_INDICATOR_CORNER_RADIUS_DP)
                                .build());
            }
            if (rightButton != null) {
                rightButton.setForeground(
                        new FocusIndicatorDrawable.Builder(getContext())
                                .withVerticalPaddingAdjustment(
                                        FOCUS_INDICATOR_VERTICAL_PADDING_ADJUSTMENT_DP)
                                .withCornerRadius(FOCUS_INDICATOR_CORNER_RADIUS_DP)
                                .build());
            }
        }

        if (viewPager.getAdapter() != null) {
            PreviewPagerController controller =
                    mControllerRef != null ? mControllerRef.get() : null;
            if (controller == null || controller.getViewPager() != viewPager) {
                if (controller != null) {
                    controller.destroy();
                }
                controller = new PreviewPagerController(
                        viewPager, pageIndicator, leftButton, rightButton, mStateKey);
                mControllerRef = new WeakReference<>(controller);
            } else {
                controller.update();
            }
        } else if (pageIndicator != null) {
            pageIndicator.setVisibility(View.GONE);
        }
    }

    /**
     * Set the minimum preview layout horizontal inner padding.
     */
    void setLayoutMinHorizontalPadding(int layoutMinHorizontalPadding) {
        mLayoutMinHorizontalPadding = layoutMinHorizontalPadding;
    }

    /**
     * Set the minimum preview background view horizontal inner padding.
     */
    void setBackgroundMinHorizontalPadding(int backgroundMinHorizontalPadding) {
        mBackgroundMinHorizontalPadding = backgroundMinHorizontalPadding;
    }

    @VisibleForTesting
    void adjustPaddings(FrameLayout previewLayout, LinearLayout backgroundView) {
        previewLayout.setPadding(
                Math.max(previewLayout.getPaddingStart(), mLayoutMinHorizontalPadding),
                previewLayout.getPaddingTop(),
                Math.max(previewLayout.getPaddingEnd(), mLayoutMinHorizontalPadding),
                previewLayout.getPaddingBottom()
        );
        backgroundView.setPadding(
                Math.max(backgroundView.getPaddingStart(), mBackgroundMinHorizontalPadding),
                backgroundView.getPaddingTop(),
                Math.max(backgroundView.getPaddingEnd(), mBackgroundMinHorizontalPadding),
                backgroundView.getPaddingBottom()
        );
    }

    /**
     * Sets the {@link PreviewPagerAdapter} for the preview.
     *
     * @param previewAdapter The adapter to use for displaying preview pages.
     */
    public void setPreviewAdapter(PreviewPagerAdapter previewAdapter) {
        if (previewAdapter != mPreviewAdapter) {
            mPreviewAdapter = previewAdapter;
            notifyChanged();
        }
    }

    public void setLastLayerIndex(int lastLayerIndex) {
        mLastLayerIndex = lastLayerIndex;
    }

    private int getCurrentItem() {
        PreviewPagerController controller =
                mControllerRef != null ? mControllerRef.get() : null;
        if (controller != null) {
            return controller.getViewPager().getCurrentItem();
        }
        PreviewPagerViewModel viewModel = PreviewPagerViewModel.get(getContext());
        if (viewModel != null) {
            Integer savedIndex = viewModel.getPageIndex(mStateKey);
            if (savedIndex != null) {
                return savedIndex;
            }
        }
        boolean isLayoutRtl = getContext().getResources().getConfiguration().getLayoutDirection()
                == View.LAYOUT_DIRECTION_RTL;
        return isLayoutRtl && mPreviewAdapter != null ? mPreviewAdapter.getCount() - 1 : 0;
    }

    private void updateAdapterIfNeeded(ViewPager viewPager,
            PreviewPagerAdapter previewAdapter) {
        if (viewPager.getAdapter() == previewAdapter) {
            return;
        }

        viewPager.setAdapter(previewAdapter);

        if (previewAdapter == null) {
            PreviewPagerViewModel viewModel = PreviewPagerViewModel.get(getContext());
            if (viewModel != null) {
                viewModel.setPageIndex(mStateKey, 0);
            }
        }
    }

    private void init() {
        // set up the minimum horizontal paddings
        setLayoutMinHorizontalPadding(getContext().getResources().getDimensionPixelSize(
                R.dimen.text_reading_preview_layout_padding_horizontal_min));
        setBackgroundMinHorizontalPadding(getContext().getResources().getDimensionPixelSize(
                R.dimen.text_reading_preview_background_padding_horizontal_min));

        setLayoutResource(R.layout.accessibility_text_reading_preview);
    }

    /**
     * Notifies the preview pager that the configuration has changed.
     *
     * @param pagerIndex The index of the current configuration in preview pager.
     */
    public void notifyPreviewPagerChanged(int pagerIndex) {
        Preconditions.checkNotNull(mPreviewAdapter,
                "Preview adapter is null, you should init the preview adapter first");

        if (pagerIndex != mLastLayerIndex) {
            mPreviewAdapter.setPreviewLayer(pagerIndex, mLastLayerIndex, getCurrentItem(),
                    /* animate= */ false);
        }

        mLastLayerIndex = pagerIndex;
    }
}
