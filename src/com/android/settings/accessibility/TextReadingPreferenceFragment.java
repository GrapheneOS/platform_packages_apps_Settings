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

import android.app.Activity;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;

import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroupAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.android.settings.R;
import com.android.settings.accessibility.textreading.ui.FocusTarget;
import com.android.settings.accessibility.textreading.ui.FocusTargetViewModel;
import com.android.settings.accessibility.textreading.ui.TextReadingPreview;
import com.android.settings.accessibility.textreading.ui.TextReadingScreen;
import com.android.settings.accessibility.textreading.ui.TextReadingScreenFromNotification;
import com.android.settings.accessibility.textreading.ui.TextReadingScreenInAnythingElse;
import com.android.settings.accessibility.textreading.ui.TextReadingScreenInSuw;
import com.android.settings.accessibility.textreading.ui.TextReadingScreenOnAccessibility;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.overlay.FeatureFactory;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * Accessibility settings for adjusting the system features which are related to the reading. For
 * example, bold text, high contrast text, display size, font size and so on.
 */
public class TextReadingPreferenceFragment extends DashboardFragment {
    public static final String EXTRA_LAUNCHED_FROM = "launched_from";
    private static final String TAG = "TextReadingPreferenceFragment";
    private static final String SETUP_WIZARD_PACKAGE = "setupwizard";
    static final String PREVIEW_KEY = TextReadingPreview.KEY;
    private int mEntryPoint = EntryPoint.UNKNOWN_ENTRY;
    @Nullable private FocusTargetViewModel mFocusViewModel;

    /**
     * The entry point which launches the {@link TextReadingPreferenceFragment}.
     *
     * <p>This should only be used for logging.
     */
    @Retention(RetentionPolicy.SOURCE)
    @IntDef({
            EntryPoint.UNKNOWN_ENTRY,
            EntryPoint.SUW_VISION_SETTINGS,
            EntryPoint.SUW_ANYTHING_ELSE,
            EntryPoint.DISPLAY_SETTINGS,
            EntryPoint.ACCESSIBILITY_SETTINGS,
            EntryPoint.HIGH_CONTRAST_TEXT_NOTIFICATION,
    })
    public @interface EntryPoint {
        int UNKNOWN_ENTRY = 0;
        int SUW_VISION_SETTINGS = 1;
        int SUW_ANYTHING_ELSE = 2;
        int DISPLAY_SETTINGS = 3;
        int ACCESSIBILITY_SETTINGS = 4;
        int HIGH_CONTRAST_TEXT_NOTIFICATION = 5;
    }

    @Override
    public void onActivityCreated(Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);
        final View rootView = getActivity().getWindow().peekDecorView();
        if (rootView != null) {
            rootView.setAccessibilityPaneTitle(getString(
                    R.string.accessibility_text_reading_options_title));
        }
        updateEntryPoint();
        if (mEntryPoint == EntryPoint.HIGH_CONTRAST_TEXT_NOTIFICATION
                // Only log this counter during the first launch, not during activity refresh
                && savedInstanceState == null) {
            FeatureFactory.getFeatureFactory().getMetricsFeatureProvider().action(
                    getContext(),
                    SettingsEnums.ACTION_HIGH_CONTRAST_TEXT_MIGRATION_NOTIFICATION_OPENED_SETTINGS,
                    getContext().getPackageName());
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // TODO(b/496229275) Move this logic to a more general place since other Settings fragments
        // that cause configuration changes experience this issue.
        final FragmentActivity activity = getActivity();
        if (activity != null) {
            mFocusViewModel = new ViewModelProvider(activity).get(FocusTargetViewModel.class);
            setupFocusRestoration();
            Log.d(TAG, "Initialized FocusTargetViewModel and focus restoration");
        }
    }

    @Override
    protected int getPreferenceScreenResId() {
        // The Preference Hierarchy is programmatically generated by the TextReadingScreen
        return 0;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.ACCESSIBILITY_TEXT_READING_OPTIONS;
    }

    protected boolean isCallingFromAnythingElseEntryPoint() {
        final Activity activity = getActivity();
        final String callingPackage = activity != null ? activity.getCallingPackage() : null;

        return callingPackage != null && callingPackage.contains(SETUP_WIZARD_PACKAGE);
    }

    private void updateEntryPoint() {
        final Bundle bundle = getArguments();
        if (bundle != null && bundle.containsKey(EXTRA_LAUNCHED_FROM)) {
            mEntryPoint = bundle.getInt(EXTRA_LAUNCHED_FROM, EntryPoint.UNKNOWN_ENTRY);
            return;
        }

        mEntryPoint = isCallingFromAnythingElseEntryPoint()
                ? EntryPoint.SUW_ANYTHING_ELSE : EntryPoint.UNKNOWN_ENTRY;
    }

    @Override
    public @Nullable String getPreferenceScreenBindingKey(@NonNull Context context) {
        String screenKey = super.getPreferenceScreenBindingKey(context);
        if (TextUtils.isEmpty(screenKey)) {
            // This is the scenario where the previous screen is not a PreferenceScreenMetadata.
            updateEntryPoint();
            screenKey = switch (mEntryPoint) {
                case EntryPoint.SUW_VISION_SETTINGS -> TextReadingScreenInSuw.KEY;
                case EntryPoint.SUW_ANYTHING_ELSE -> TextReadingScreenInAnythingElse.KEY;
                case EntryPoint.ACCESSIBILITY_SETTINGS -> TextReadingScreenOnAccessibility.KEY;
                case EntryPoint.HIGH_CONTRAST_TEXT_NOTIFICATION ->
                        TextReadingScreenFromNotification.KEY;
                default -> TextReadingScreen.KEY;
            };
        }
        return screenKey;
    }

    /**
     * Sets up listeners to track and restore focus within the RecyclerView.
     *
     * <p>When a user changes settings like display size or text size, the UI may recompose,
     * causing the RecyclerView to temporarily detach its views and lose focus. We use a
     * {@link FocusTargetViewModel} to save the exact preference and view ID that the user
     * was focused on.
     *
     * <p>We intentionally ignore focus changes when the list itself does not have focus
     * (e.g., during the transient state of recomposition) to avoid prematurely clearing
     * our saved target. Once the view is reattached to the window, we restore the focus
     * and then clear the target.
     */
    private void setupFocusRestoration() {
        final RecyclerView listView = getListView();

        // Track which preference item and child view is focused.
        listView.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, focusedView) -> {
            if (focusedView == null || !listView.hasFocus()) {
                return;
            }

            final int focusedViewId = focusedView.getId();
            final String preferenceKey = getPreferenceKeyForView(listView, focusedView);
            if (preferenceKey != null && focusedViewId != View.NO_ID && mFocusViewModel != null) {
                mFocusViewModel.setFocusTarget(preferenceKey, focusedViewId);
                Log.d(TAG, "Updated focus target: PreferenceKey=" + preferenceKey + ", ViewId="
                        + focusedViewId);
            }
        });

        // Setup focus restoration
        listView.addOnChildAttachStateChangeListener(
            new RecyclerView.OnChildAttachStateChangeListener() {
                @Override
                public void onChildViewAttachedToWindow(@NonNull View view) {
                    if (mFocusViewModel == null) {
                        return;
                    }

                    final FocusTarget target = mFocusViewModel.getFocusTarget().getValue();
                    if (target == null) {
                        return;
                    }

                    final int targetViewId = target.getViewId();
                    final String targetPreferenceKey = target.getPreferenceKey();
                    final String preferenceKey = getPreferenceKeyForView(listView, view);
                    if (preferenceKey == null || !preferenceKey.equals(targetPreferenceKey)) {
                        return;
                    }

                    Log.d(TAG,
                            "Attempting to restore focus: PreferenceKey=" + targetPreferenceKey
                                    + ", ViewId=" + targetViewId);

                    final View viewToFocus = view.findViewById(targetViewId);
                    if (viewToFocus == null) {
                        Log.d(TAG, "Unable to find view: PreferenceKey=" + targetPreferenceKey
                                + ", ViewId=" + targetViewId);
                        return;
                    }

                    view.post(() -> {
                        viewToFocus.requestFocus();
                        Log.d(TAG,
                                "Focus restored: PreferenceKey=" + preferenceKey + ", ViewId="
                                        + targetViewId);
                    });

                    mFocusViewModel.clearFocusTarget();
                }

                @Override
                public void onChildViewDetachedFromWindow(@NonNull View view) {}
            });
    }

    /**
     * Helper to get the Preference key associated with a View inside the RecyclerView.
     */
    @Nullable
    private static String getPreferenceKeyForView(@NonNull RecyclerView listView,
            @NonNull View view) {
        final View itemView = listView.findContainingItemView(view);
        if (itemView == null) {
            return null;
        }

        final int position = listView.getChildAdapterPosition(itemView);
        if (position == RecyclerView.NO_POSITION) {
            return null;
        }

        final RecyclerView.Adapter adapter = listView.getAdapter();
        if (!(adapter instanceof PreferenceGroupAdapter)) {
            return null;
        }

        final Preference preference = ((PreferenceGroupAdapter) adapter).getItem(position);
        if (preference == null) {
            return null;
        }

        return preference.getKey();
    }
}
