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

import static android.provider.Settings.ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS;

import static com.android.internal.accessibility.AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME;
import static com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_COMPONENT_NAME;
import static com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_CONTROLLER_NAME;
import static com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType.HARDWARE;
import static com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType.QUICK_SETTINGS;
import static com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType.SOFTWARE;
import static com.android.internal.accessibility.common.ShortcutConstants.UserShortcutType.TRIPLETAP;

import static com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_DEFERRED_SETUP;
import static com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_FIRST_RUN;
import static com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_PRE_DEFERRED_SETUP;
import static com.google.android.setupcompat.util.WizardManagerHelper.EXTRA_IS_SETUP_FLOW;
import static com.google.common.truth.Truth.assertThat;

import static org.robolectric.Shadows.shadowOf;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.testing.FragmentScenario;
import androidx.lifecycle.Lifecycle;
import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;
import androidx.test.core.app.ApplicationProvider;

import com.android.internal.accessibility.common.ShortcutConstants;
import com.android.internal.accessibility.util.ShortcutUtils;
import com.android.settings.R;
import com.android.settings.SettingsActivity;
import com.android.settings.SubSettings;
import com.android.settings.accessibility.AccessibilityUtil;
import com.android.settings.accessibility.PreferredShortcuts;
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider;
import com.android.settings.testutils.AccessibilityTestUtils;
import com.android.settings.testutils.SettingsStoreRule;
import com.android.settings.testutils.shadow.SettingsShadowResources;
import com.android.settings.testutils.shadow.ShadowAccessibilityManager;
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider;
import com.android.settingslib.utils.StringUtil;

import com.google.android.setupcompat.util.WizardManagerHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tests for {@link EditShortcutsPreferenceFragment}
 */
@Config(shadows = {
        SettingsShadowResources.class,
        ShadowAccessibilityManager.class
})
@RunWith(RobolectricTestRunner.class)
public class EditShortcutsPreferenceFragmentTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    @Rule
    public final SettingsStoreRule mSettingsStoreRule = new SettingsStoreRule();

    private static final int METRICS_CATEGORY = 123;
    private static final CharSequence SCREEN_TITLE = "Fake shortcut title";
    private static final ComponentName TARGET_FAKE_COMPONENT =
            new ComponentName("FakePackage", "FakeClass");
    private static final ComponentName TARGET_FAKE_COMPONENT_TILE =
            new ComponentName("FakePackage", "FakeTile");
    private static final String TARGET = MAGNIFICATION_CONTROLLER_NAME;
    private static final Set<String> TARGETS = Set.of(TARGET);

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final ShadowAccessibilityManager mShadowA11yManager =
            Shadow.extract(mContext.getSystemService(AccessibilityManager.class));

    private FragmentActivity mActivity;
    private FragmentScenario<EditShortcutsPreferenceFragment> mFragmentScenario;

    @Before
    public void setUp() {
        AccessibilityTestUtils.setSoftwareShortcutMode(mContext, /* gestureNavEnabled= */
                true, /* floatingButtonEnabled= */ false);
        SettingsShadowResources.overrideResource(
                com.android.internal.R.bool.config_quickSettingsSupported, true);
        mShadowA11yManager.setA11yFeatureToTileMap(
                Map.of(TARGET_FAKE_COMPONENT, TARGET_FAKE_COMPONENT_TILE));

        mActivity = Robolectric.buildActivity(FragmentActivity.class).get();
    }

    @After
    public void cleanUp() {
        if (mFragmentScenario != null) {
            mFragmentScenario.close();
        }
        AccessibilityRepositoryProvider.resetInstanceForTesting();
    }

    @Test
    public void showEditShortcutScreen_targetIsMagnification_launchSubSetting() {
        EditShortcutsPreferenceFragment.showEditShortcutScreen(
                mActivity, METRICS_CATEGORY, SCREEN_TITLE,
                MAGNIFICATION_COMPONENT_NAME, /* fromIntent= */ null);

        assertLaunchSubSettingWithCurrentTargetComponents(
                MAGNIFICATION_CONTROLLER_NAME, /* isInSuw= */ false);
    }

    @Test
    public void showEditShortcutScreen_launchSubSetting() {
        EditShortcutsPreferenceFragment.showEditShortcutScreen(
                mActivity, METRICS_CATEGORY, SCREEN_TITLE,
                TARGET_FAKE_COMPONENT, /* fromIntent= */ null);

        assertLaunchSubSettingWithCurrentTargetComponents(
                TARGET_FAKE_COMPONENT.flattenToString(), /* isInSuw= */ false);
    }

    @Test
    public void showEditShortcutScreen_inSuw_launchSubSettingWithSuw() {
        EditShortcutsPreferenceFragment.showEditShortcutScreen(
                mActivity, METRICS_CATEGORY, SCREEN_TITLE,
                TARGET_FAKE_COMPONENT, setIntentInSuw(new Intent(), /* isInSuw= */ true));

        assertLaunchSubSettingWithCurrentTargetComponents(
                TARGET_FAKE_COMPONENT.flattenToString(), /* isInSuw= */ true);
    }

    @Test
    public void shortcutDescriptionPref_defaultLaunch_notVisible() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);

        mFragmentScenario.onFragment(fragment -> {
            Preference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_description_pref));
            assertThat(preference.isVisible()).isFalse();
        });
    }

    @Test
    public void shortcutDescriptionPref_launchFromAction_singleTarget_notVisible() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, List.of(TARGET),
                ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);

        mFragmentScenario.onFragment(fragment -> {
            Preference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_description_pref));
            assertThat(preference.isVisible()).isFalse();
        });
    }

    @Test
    public void shortcutDescriptionPref_launchFromAction_multipleTargets_isVisible() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false,
                // Both of these components are system components with known labels, so we don't
                // need to mock AccessibilityManager with fake labels.
                List.of(TARGET, DALTONIZER_COMPONENT_NAME.flattenToString()),
                ACTION_ACCESSIBILITY_SHORTCUT_SETTINGS);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);

        mFragmentScenario.onFragment(fragment -> {
            Preference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_description_pref));
            assertThat(preference.isVisible()).isTrue();
        });
    }

    @Test
    public void onVolumeKeysShortcutSettingChanged_volumeKeyShortcutCheckboxUpdated() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);

        mShadowA11yManager.setAccessibilityShortcutTargets(HARDWARE, List.of(TARGET));
        ShortcutUtils.optInValueToSettings(mContext, HARDWARE, TARGET);

        mFragmentScenario.onFragment(fragment -> {
            TwoStatePreference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_volume_keys_pref));
            assertThat(preference.isChecked()).isTrue();
        });
    }

    @Test
    public void onSoftwareShortcutSettingsChanged_softwareShortcutsCheckboxUpdated() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);

        mShadowA11yManager.setAccessibilityShortcutTargets(SOFTWARE, List.of(TARGET));
        ShortcutUtils.optInValueToSettings(
                mContext, ShortcutConstants.UserShortcutType.SOFTWARE, TARGET);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        mFragmentScenario.onFragment(fragment -> {
            TwoStatePreference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_fab_pref));
            assertThat(preference.isChecked()).isTrue();
            preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_gesture_pref));
            assertThat(preference.isChecked()).isFalse();
        });
    }

    @Test
    public void onTripleTapShortcutSettingChanged_tripleTapShortcutCheckboxUpdated() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);

        mShadowA11yManager.setAccessibilityShortcutTargets(TRIPLETAP, List.of(TARGET));
        Settings.Secure.putInt(
                mContext.getContentResolver(),
                Settings.Secure.ACCESSIBILITY_DISPLAY_MAGNIFICATION_ENABLED,
                AccessibilityUtil.State.ON);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        mFragmentScenario.onFragment(fragment -> {
            TwoStatePreference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_triple_tap_pref));
            assertThat(preference.isChecked()).isTrue();
        });
    }

    @Test
    public void fragmentResumed_enableTouchExploration_gestureSummaryUpdated() {
        String expectedSummary = StringUtil.getIcuPluralsString(mContext, 3,
                R.string.accessibility_shortcut_edit_dialog_summary_gesture);
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);

        mShadowA11yManager.setTouchExplorationEnabled(true);

        mFragmentScenario.onFragment(fragment -> {
            Preference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_gesture_pref));
            assertThat(preference.getSummary().toString()).isEqualTo(expectedSummary);
        });
    }

    @Test
    public void fragmentResumed_enableTouchExploration_qsShortcutOptionSummaryUpdated() {
        String expectedSummary = StringUtil.getIcuPluralsString(mContext, 2,
                R.string.accessibility_shortcut_edit_dialog_summary_quick_settings);
        mFragmentScenario = createFragScenario(
                /* isInSuw= */ false, TARGET_FAKE_COMPONENT.flattenToString());
        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);

        mShadowA11yManager.setTouchExplorationEnabled(true);

        mFragmentScenario.onFragment(fragment -> {
            Preference preference = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_quick_settings_pref));
            assertThat(preference.getSummary().toString()).isEqualTo(expectedSummary);
        });
    }

    @Test
    public void onAdvancedPreferenceClicked_advancedShouldBecomeInvisible() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);
        mFragmentScenario.onFragment(fragment -> {
            Preference advanced = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcuts_advanced_collapsed));
            assertThat(advanced.isVisible()).isTrue();

            advanced.performClick();
            ShadowLooper.idleMainLooper();

            assertThat(advanced.isVisible()).isFalse();
        });
    }

    @Test
    public void fragmentCreated_tripleTapEnabled_automaticallyExpanded() {
        mShadowA11yManager.setAccessibilityShortcutTargets(TRIPLETAP, List.of(TARGET));
        Settings.Secure.putInt(
                mContext.getContentResolver(),
                Settings.Secure.ACCESSIBILITY_DISPLAY_MAGNIFICATION_ENABLED,
                AccessibilityUtil.State.ON);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);
        mFragmentScenario.onFragment(fragment -> {
            Preference advanced = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcuts_advanced_collapsed));
            assertThat(advanced.isVisible()).isFalse();

            Preference tripleTap = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcut_triple_tap_pref));
            assertThat(tripleTap.isVisible()).isTrue();
        });
    }

    @Test
    public void fragmentRecreated_expanded_advancedRemainInvisible() {
        onAdvancedPreferenceClicked_advancedShouldBecomeInvisible();

        mFragmentScenario.recreate();

        mFragmentScenario.onFragment(fragment -> {
            Preference advanced = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcuts_advanced_collapsed));
            assertThat(advanced.isVisible()).isFalse();
        });
    }

    @Test
    public void fragmentRecreated_collapsed_advancedRemainVisible() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);

        mFragmentScenario.recreate();

        mFragmentScenario.onFragment(fragment -> {
            Preference advanced = fragment.findPreference(
                    mContext.getString(R.string.accessibility_shortcuts_advanced_collapsed));
            assertThat(advanced.isVisible()).isTrue();
        });
    }

    @Test
    public void fragmentResumed_preferredShortcutsUpdated() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);
        // Move the fragment to the background
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);
        assertThat(
                PreferredShortcuts.retrieveUserShortcutType(
                        mContext, TARGET, SOFTWARE)
        ).isEqualTo(SOFTWARE);
        // Update the chosen shortcut type to Volume keys while the fragment is in the background
        ShortcutUtils.optInValueToSettings(
                mContext, HARDWARE, TARGET);

        mFragmentScenario.moveToState(Lifecycle.State.RESUMED);

        assertThat(
                PreferredShortcuts.retrieveUserShortcutType(
                        mContext, TARGET, SOFTWARE)
        ).isEqualTo(HARDWARE);
    }

    @Test
    public void onVolumeKeysShortcutSettingChanged_preferredShortcutsUpdated() {
        mFragmentScenario = createFragScenario(/* isInSuw= */ false, TARGET);
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);
        assertThat(
                PreferredShortcuts.retrieveUserShortcutType(
                        mContext, TARGET, SOFTWARE)
        ).isEqualTo(SOFTWARE);

        mShadowA11yManager.setAccessibilityShortcutTargets(HARDWARE, List.of(TARGET));
        ShortcutUtils.optInValueToSettings(mContext, HARDWARE, TARGET);

        // Calls onFragment so that the change to Setting is notified to its observer
        mFragmentScenario.onFragment(fragment ->
                assertThat(
                        PreferredShortcuts.retrieveUserShortcutType(
                                mContext, TARGET, SOFTWARE)
                ).isEqualTo(HARDWARE)
        );

    }

    @Test
    public void onQuickSettingsShortcutSettingChanged_preferredShortcutsUpdated() {
        final String target = TARGET_FAKE_COMPONENT.flattenToString();
        mFragmentScenario = createFragScenario(
                /* isInSuw= */ false, TARGET_FAKE_COMPONENT.flattenToString());
        mFragmentScenario.moveToState(Lifecycle.State.CREATED);
        int currentPreferredShortcut =
                PreferredShortcuts.retrieveUserShortcutType(mContext, target, SOFTWARE);
        assertThat(currentPreferredShortcut
                & QUICK_SETTINGS).isEqualTo(0);

        mShadowA11yManager.setAccessibilityShortcutTargets(QUICK_SETTINGS, List.of(target));
        ShortcutUtils.optInValueToSettings(
                mContext, QUICK_SETTINGS, target);
        ShadowLooper.idleMainLooper();

        // Calls onFragment so that the change to Setting is notified to its observer
        mFragmentScenario.onFragment(fragment ->
                assertThat(
                        PreferredShortcuts.retrieveUserShortcutType(
                                mContext, target, SOFTWARE)
                ).isEqualTo(QUICK_SETTINGS)
        );
    }

    private void assertLaunchSubSettingWithCurrentTargetComponents(
            String componentName, boolean isInSuw) {
        Intent intent = shadowOf(mActivity.getApplication()).getNextStartedActivity();

        assertThat(intent).isNotNull();
        assertThat(intent.getAction()).isEqualTo(Intent.ACTION_MAIN);
        assertThat(intent.getComponent()).isEqualTo(
                new ComponentName(mActivity, SubSettings.class));
        assertThat(intent.getExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT))
                .isEqualTo(EditShortcutsPreferenceFragment.class.getName());
        assertThat(intent.getExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_TITLE))
                .isEqualTo(SCREEN_TITLE.toString());
        assertThat(intent.getExtra(
                MetricsFeatureProvider.EXTRA_SOURCE_METRICS_CATEGORY)).isEqualTo(METRICS_CATEGORY);
        Bundle args = (Bundle) intent.getExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS);
        assertThat(args).isNotNull();
        assertThat(Arrays.stream(args.getStringArray(
                EditShortcutsPreferenceFragment.ARG_KEY_SHORTCUT_TARGETS)).toList())
                .containsExactly(componentName);
        assertThat(WizardManagerHelper.isAnySetupWizard(intent)).isEqualTo(isInSuw);
    }

    private FragmentScenario<EditShortcutsPreferenceFragment> createFragScenario(
            boolean isInSuw, String target) {
        return createFragScenario(isInSuw, List.of(target), null);
    }
    private FragmentScenario<EditShortcutsPreferenceFragment> createFragScenario(
            boolean isInSuw, List<String> targets, @Nullable String intentAction) {
        Bundle args = new Bundle();
        args.putStringArray(
                EditShortcutsPreferenceFragment.ARG_KEY_SHORTCUT_TARGETS,
                targets.toArray(new String[0]));
        FragmentScenario<EditShortcutsPreferenceFragment> scenario =
                FragmentScenario.launch(
                        EditShortcutsPreferenceFragment.class, args,
                        /* themeResId= */ 0, Lifecycle.State.INITIALIZED);
        scenario.onFragment(fragment -> {
            Intent intent = fragment.requireActivity().getIntent();
            intent.putExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT_TITLE, SCREEN_TITLE);
            setIntentInSuw(intent, isInSuw);
            if (intentAction != null) {
                intent.setAction(intentAction);
            }
            fragment.requireActivity().setIntent(intent);
        });
        return scenario;
    }

    private Intent setIntentInSuw(Intent intent, boolean isInSuw) {
        intent.putExtra(EXTRA_IS_SETUP_FLOW, isInSuw);
        intent.putExtra(EXTRA_IS_FIRST_RUN, isInSuw);
        intent.putExtra(EXTRA_IS_PRE_DEFERRED_SETUP, isInSuw);
        intent.putExtra(EXTRA_IS_DEFERRED_SETUP, isInSuw);
        return intent;
    }
}
