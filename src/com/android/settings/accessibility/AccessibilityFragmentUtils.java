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

package com.android.settings.accessibility;

import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.CollectionItemInfoCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroupAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.RecyclerViewAccessibilityDelegate;

import com.android.settings.applications.SpacePreference;
import com.android.settingslib.widget.IllustrationPreference;
import com.android.settingslib.widget.LayoutPreference;

/** Utilities for {@code Settings > Accessibility} fragments. */
public class AccessibilityFragmentUtils {
    // TODO: b/350782252 - Replace with an official library-provided solution when available.
    /**
     * Modifies the existing {@link RecyclerViewAccessibilityDelegate} of the provided
     * {@link RecyclerView} for this fragment to report the number of visible and important
     * items on this page via the RecyclerView's {@link AccessibilityNodeInfo}.
     *
     * <p><strong>Note:</strong> This is special-cased to the structure of these fragments:
     * one column, N rows (one per preference, including category titles and header+footer
     * preferences), <=N 'important' rows (image prefs without content descriptions). This
     * is not intended for use with generic {@link RecyclerView}s.
     */
    // TODO(b/543069859): Remove this custom delegate once TalkBack has a way to handle
    // getImportantForAccessibilityItemCount() gracefully and standardizes counts generically.
    public static RecyclerView addCollectionInfoToAccessibilityDelegate(RecyclerView recyclerView) {
        final RecyclerViewAccessibilityDelegate delegate =
                recyclerView.getCompatAccessibilityDelegate();
        if (delegate == null) {
            // No delegate, so do nothing. This should not occur for real RecyclerViews.
            return recyclerView;
        }
        final boolean isPc = recyclerView.getContext().getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_PC);
        recyclerView.setAccessibilityDelegateCompat(
                new RvAccessibilityDelegateWrapper(recyclerView, delegate) {
                    @Nullable private AccessibilityDelegateCompat mItemDelegate;

                    @Override
                    public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                            @NonNull AccessibilityNodeInfoCompat info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        if (!(recyclerView.getAdapter()
                                instanceof final PreferenceGroupAdapter preferenceGroupAdapter)) {
                            return;
                        }
                        final int visibleCount = preferenceGroupAdapter.getItemCount();
                        int importantCount = 0;
                        for (int i = 0; i < visibleCount; i++) {
                            if (isPreferenceImportantToA11y(preferenceGroupAdapter.getItem(i))) {
                                importantCount++;
                            }
                        }
                        // Only override rowCount/itemCount to importantCount on Desktop
                        final int count = isPc ? importantCount : visibleCount;
                        info.unwrap().setCollectionInfo(
                                new AccessibilityNodeInfo.CollectionInfo(
                                        /*rowCount=*/count,
                                        /*columnCount=*/1,
                                        /*hierarchical=*/false,
                                        AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE,
                                        /*itemCount=*/count,
                                        /*importantForAccessibilityItemCount=*/importantCount));
                    }

                    @Override
                    @NonNull
                    public AccessibilityDelegateCompat getItemDelegate() {
                        // Retain standard handset behavior for non-PC form factors
                        if (!isPc) {
                            return super.getItemDelegate();
                        }
                        if (mItemDelegate == null) {
                            final AccessibilityDelegateCompat originalItemDelegate =
                                    super.getItemDelegate();
                            mItemDelegate = new AccessibilityDelegateCompat() {
                                @Override
                                public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                        @NonNull AccessibilityNodeInfoCompat info) {
                                    originalItemDelegate.onInitializeAccessibilityNodeInfo(
                                            host, info);
                                    if (!(recyclerView.getAdapter()
                                            instanceof final PreferenceGroupAdapter
                                                    preferenceGroupAdapter)) {
                                        return;
                                    }
                                    final int position = recyclerView.getChildAdapterPosition(host);
                                    if (position == RecyclerView.NO_POSITION) {
                                        return;
                                    }
                                    final Preference pref =
                                            preferenceGroupAdapter.getItem(position);
                                    if (pref == null) {
                                        return;
                                    }

                                    if (!isPreferenceImportantToA11y(pref)) {
                                        info.setCollectionItemInfo(null);
                                        return;
                                    }

                                    int importantIndex = 0;
                                    // Note: Dynamic O(N) iteration is sufficient here
                                    // as Settings preference lists are typically small.
                                    // If performance issues arise during future profiling,
                                    // consider pre-calculating and caching cumulative
                                    // "important" indices in the adapter or utility
                                    // whenever the backing data set changes.
                                    for (int i = 0; i < position; i++) {
                                        if (isPreferenceImportantToA11y(
                                                preferenceGroupAdapter.getItem(i))) {
                                            importantIndex++;
                                        }
                                    }

                                    boolean isSelected = false;
                                    final CollectionItemInfoCompat originalInfo =
                                            info.getCollectionItemInfo();
                                    if (originalInfo != null) {
                                        isSelected = originalInfo.isSelected();
                                    }

                                    info.setCollectionItemInfo(
                                            CollectionItemInfoCompat.obtain(
                                                    /*rowIndex=*/importantIndex,
                                                    /*rowSpan=*/1,
                                                    /*columnIndex=*/0,
                                                    /*columnSpan=*/1,
                                                    /*heading=*/info.isHeading(),
                                                    /*selected=*/isSelected));
                                }
                            };
                        }
                        return mItemDelegate;
                    }
                });
        return recyclerView;
    }

    /**
     * Returns whether the preference will be marked as important to accessibility for the sake
     * of calculating {@link AccessibilityNodeInfo.CollectionInfo} counts.
     *
     * <p>The accessibility service itself knows this information for an individual preference
     * on the screen, but it expects the preference's {@link RecyclerView} to also provide the
     * same information for its entire set of adapter items.
     */
    @VisibleForTesting
    static boolean isPreferenceImportantToA11y(Preference pref) {
        if (pref instanceof SpacePreference
                || (pref instanceof IllustrationPreference illustrationPref
                        && TextUtils.isEmpty(illustrationPref.getContentDescription()))
                || pref instanceof PaletteListPreference) {
            // These preferences are blank spacers or decorative illustrations without description.
            return false;
        }
        // Only exclude empty structural categories or layout placeholders.
        if (pref instanceof PreferenceCategory || pref instanceof LayoutPreference) {
            if (isBlank(pref.getTitle()) && isBlank(pref.getSummary())) {
                return false;
            }
        }
        // All other preferences (including active items, headings with titles) are important.
        return true;
    }

    private static boolean isBlank(CharSequence cs) {
        return TextUtils.isEmpty(cs) || TextUtils.getTrimmedLength(cs) == 0;
    }

    /**
     * Wrapper around a {@link RecyclerViewAccessibilityDelegate} that allows customizing
     * a subset of methods and while also deferring to the original. All overridden methods
     * in instantiations of this class should call {@code super}.
     */
    private static class RvAccessibilityDelegateWrapper extends RecyclerViewAccessibilityDelegate {
        private final RecyclerViewAccessibilityDelegate mOriginal;

        RvAccessibilityDelegateWrapper(RecyclerView recyclerView,
                RecyclerViewAccessibilityDelegate original) {
            super(recyclerView);
            mOriginal = original;
        }

        @Override
        public boolean performAccessibilityAction(@NonNull View host, int action, Bundle args) {
            return mOriginal.performAccessibilityAction(host, action, args);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                @NonNull AccessibilityNodeInfoCompat info) {
            mOriginal.onInitializeAccessibilityNodeInfo(host, info);
        }

        @Override
        public void onInitializeAccessibilityEvent(@NonNull View host,
                @NonNull AccessibilityEvent event) {
            mOriginal.onInitializeAccessibilityEvent(host, event);
        }

        @Override
        @NonNull
        public AccessibilityDelegateCompat getItemDelegate() {
            if (mOriginal == null) {
                // Needed for super constructor which calls getItemDelegate before mOriginal is
                // defined, but unused by actual clients of this RecyclerViewAccessibilityDelegate
                // which invoke getItemDelegate() after the constructor finishes.
                return new ItemDelegate(this);
            }
            return mOriginal.getItemDelegate();
        }
    }
}
