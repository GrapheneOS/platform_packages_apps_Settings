/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.settings.accessibility.shortcuts;

import static android.app.Activity.RESULT_CANCELED;

import static com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_COMPONENT_NAME;
import static com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_CONTROLLER_NAME;
import static com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT_TITLE;
import static com.android.settingslib.metadata.PreferenceScreenBindingKeyProviderKt.EXTRA_BINDING_SCREEN_ARGS;

import android.app.settings.SettingsEnums;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

import com.android.settings.R;
import com.android.settings.SetupWizardUtils;
import com.android.settings.accessibility.AccessibilitySetupWizardUtils;
import com.android.settings.accessibility.PreferenceAdapterInSuw;
import com.android.settings.accessibility.extensions.ParameterStringArrayUtils;
import com.android.settings.accessibility.shared.utils.SetupWizardUtilKt;
import com.android.settings.accessibility.shortcuts.ui.AdvancedPreference;
import com.android.settings.accessibility.shortcuts.ui.EditShortcutsScreen;
import com.android.settings.core.SubSettingLauncher;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.widget.FocusIndicatorDrawable;
import com.android.settingslib.metadata.ValidatedKeyParameters;
import com.android.settingslib.widget.SettingsThemeHelper;

import com.google.android.setupcompat.template.FooterBarMixin;
import com.google.android.setupcompat.util.DelightHelper;
import com.google.android.setupcompat.util.WizardManagerHelper;
import com.google.android.setupdesign.GlifPreferenceLayout;
import com.google.android.setupdesign.template.IconMixin;

import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.Objects;

/**
 * A screen show various accessibility shortcut options for the given a11y feature
 */
public class EditShortcutsPreferenceFragment extends DashboardFragment {
    private static final String TAG = "EditShortcutsPreferenceFragment";

    public static final String ARG_KEY_SHORTCUT_TARGETS = "targets";
    @VisibleForTesting
    static final String SAVED_STATE_IS_EXPANDED = "isExpanded";

    private static final int FOCUS_INDICATOR_HORIZONTAL_PADDING_ADJUSTMENT_DP = 45;
    private static final int FOCUS_INDICATOR_VERTICAL_PADDING_ADJUSTMENT_DP = -4;
    private static final int FOCUS_INDICATOR_CORNER_RADIUS_DP = 20;

    /**
     * Helper method to show the edit shortcut screen
     */
    public static void showEditShortcutScreen(
            Context context, int metricsCategory, CharSequence screenTitle,
            ComponentName target, Intent fromIntent) {
        Bundle args = new Bundle();

        if (MAGNIFICATION_COMPONENT_NAME.equals(target)) {
            // We can remove this branch once b/147990389 is completed
            args.putStringArray(
                    ARG_KEY_SHORTCUT_TARGETS, new String[]{MAGNIFICATION_CONTROLLER_NAME});
        } else {
            args.putStringArray(
                    ARG_KEY_SHORTCUT_TARGETS, new String[]{target.flattenToString()});
        }
        Intent toIntent = new Intent();
        if (fromIntent != null) {
            SetupWizardUtils.copySetupExtras(fromIntent, toIntent);
        }

        new SubSettingLauncher(context)
                .setDestination(EditShortcutsPreferenceFragment.class.getName())
                .setExtras(toIntent.getExtras())
                .setArguments(args)
                .setSourceMetricsCategory(metricsCategory)
                .setTitleText(screenTitle)
                .launch();
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);
        Preference preference = findPreference(AdvancedPreference.KEY);
            boolean isExpanded =
                    savedInstanceState != null
                            && savedInstanceState.getBoolean(SAVED_STATE_IS_EXPANDED);
            if (preference != null) {
                preference.setVisible(!isExpanded);
            }
        }

    @NonNull
    @Override
    public RecyclerView onCreateRecyclerView(
            @NonNull LayoutInflater inflater, @NonNull ViewGroup parent,
            @Nullable Bundle savedInstanceState) {
        if (parent instanceof GlifPreferenceLayout layout) {
            // Usually for setup wizard
            return layout.onCreateRecyclerView(inflater, parent, savedInstanceState);
        } else {
            return super.onCreateRecyclerView(inflater, parent, savedInstanceState);
        }
    }

    @Override
    protected RecyclerView.Adapter onCreateAdapter(PreferenceScreen preferenceScreen) {
        if (SettingsThemeHelper.isExpressiveTheme(requireContext())
                && WizardManagerHelper.isAnySetupWizard(getIntent())) {
            return new PreferenceAdapterInSuw(preferenceScreen) {
                @Override
                protected void configureFocusIndicator(
                        @NonNull FocusIndicatorDrawable.Builder builder,
                        int position,
                        int count) {
                    if (!SetupWizardUtilKt.shouldShowFocusRingsInSuw(requireContext())) {
                        return;
                    }
                    builder.withHorizontalPaddingAdjustment(
                                    FOCUS_INDICATOR_HORIZONTAL_PADDING_ADJUSTMENT_DP)
                            .withVerticalPaddingAdjustment(
                                    FOCUS_INDICATOR_VERTICAL_PADDING_ADJUSTMENT_DP)
                            .withCornerRadius(FOCUS_INDICATOR_CORNER_RADIUS_DP)
                            .withPositionalCornerRadii(position, count);
                }
            };
        }
        return super.onCreateAdapter(preferenceScreen);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (view instanceof GlifPreferenceLayout layout) {
            // Usually for setup wizard
            String title = null;
            Intent intent = getIntent();
            if (intent != null) {
                title = intent.getStringExtra(EXTRA_SHOW_FRAGMENT_TITLE);
            }
            final Drawable icon = AppCompatResources.getDrawable(requireContext(),
                    R.drawable.ic_accessibility_visibility);
            AccessibilitySetupWizardUtils.updateGlifPreferenceLayout(getContext(), layout, title,
                    /* description= */ null, icon);

            if (DelightHelper.shouldApplyAnimatedIcon(getContext())) {
                final IconMixin iconMixin = layout.getMixin(IconMixin.class);
                iconMixin.setAnimatedIcon(R.raw.icon_visibility);
            }

            FooterBarMixin mixin = layout.getMixin(FooterBarMixin.class);
            AccessibilitySetupWizardUtils.setPrimaryButton(getContext(), mixin, R.string.done,
                    () -> {
                        setResult(RESULT_CANCELED);
                        finish();
                    });
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        Preference preference = findPreference(AdvancedPreference.KEY);
        outState.putBoolean(
                SAVED_STATE_IS_EXPANDED,
                preference != null && !preference.isVisible()
        );
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DIALOG_ACCESSIBILITY_SERVICE_EDIT_SHORTCUT;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return 0;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Nullable
    @Override
    public String getPreferenceScreenBindingKey(@NonNull Context context) {
        return EditShortcutsScreen.KEY;
    }

    @Nullable
    @Override
    @Deprecated(since = "This method will be removed once the catalyst framework stops passing the "
            + "arguments as a bundle. Use getPreferenceScreenBindingKeyParameters instead.")
    public Bundle getPreferenceScreenBindingArgs(@NonNull Context context) {
        return getFragmentArguments();
    }

    @Nullable
    @Override
    public ValidatedKeyParameters getPreferenceScreenBindingKeyParameters(
            @NotNull Context context
    ) {
        // TODO(b/440383851): understand whether we should provide parameters to any caller and
        // put the shortcutTargets to keyParameters
        Bundle args = getArguments();
        String[] targets = args != null ? args.getStringArray(ARG_KEY_SHORTCUT_TARGETS) : null;

        return EditShortcutsScreen.Companion.getParametersSchema().prepare(
            Map.of(
                ARG_KEY_SHORTCUT_TARGETS,
                targets != null ? ParameterStringArrayUtils.toParameterString(targets) : "[]"
            )
        );
    }

    /**
     * Retrieves the fragment arguments.
     *
     * <p>If the arguments contain PreferenceScreenBindingKeyProviderKt#EXTRA_BINDING_SCREEN_ARGS
     * the nested bundle associated with that key will be returned. Otherwise, the original
     * arguments are returned.
     *
     * @return The fragment arguments, or the nested arguments if
     * PreferenceScreenBindingKeyProviderKt#EXTRA_BINDING_SCREEN_ARGS is present.
     * @throws NullPointerException if the initial arguments are null or if the nested argument are
     *                              null
     */
    @NonNull
    private Bundle getFragmentArguments() {
        Bundle arguments = getArguments();
        Objects.requireNonNull(arguments);
        if (arguments.containsKey(EXTRA_BINDING_SCREEN_ARGS)) {
            arguments = Objects.requireNonNull(arguments.getBundle(EXTRA_BINDING_SCREEN_ARGS));
        }
        return arguments;
    }
}
