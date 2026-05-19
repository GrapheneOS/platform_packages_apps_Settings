/*
 * Copyright (C) 2016 The Android Open Source Project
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
 *
 */

package com.android.settings.search;

import static com.google.common.truth.Truth.assertThat;

import android.app.settings.SettingsEnums;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toolbar;

import androidx.fragment.app.FragmentActivity;

import com.android.settings.R;
import com.android.settings.SettingsActivity;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowActivityEmbeddingUtils;
import com.android.settings.testutils.shadow.ShadowRuleController;
import com.android.settings.testutils.shadow.ShadowUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;

@RunWith(RobolectricTestRunner.class)
public class SearchFeatureProviderImplTest {

    private SearchFeatureProviderImpl mProvider;
    private FragmentActivity mActivity;
    private ShadowPackageManager mPackageManager;

    @Before
    public void setUp() {
        FakeFeatureFactory.setupForTest();
        mActivity = Robolectric.setupActivity(FragmentActivity.class);
        mProvider = new SearchFeatureProviderImpl();
        mPackageManager = Shadows.shadowOf(mActivity.getPackageManager());
        Settings.Global.putInt(mActivity.getContentResolver(),
                Settings.Global.DEVICE_PROVISIONED, 1);
    }

    @After
    public void tearDown() {
        ShadowRuleController.reset();
    }

    /**
     * Sets up the ShadowPackageManager to successfully resolve the Settings Search intent.
     * This is required so that early checks pass and the SearchComponentName can be extracted
     * to register Activity Embedding split rules.
     */
    private void setupSearchIntentResolveInfo() {
        final String settingsIntelligencePackageName = mActivity.getString(
                R.string.config_settingsintelligence_package_name);
        final Intent searchIntent = new Intent(Settings.ACTION_APP_SEARCH_SETTINGS)
                .setPackage(settingsIntelligencePackageName);
        final ResolveInfo info = new ResolveInfo();
        final ActivityInfo activityInfo = new ActivityInfo();
        activityInfo.packageName = settingsIntelligencePackageName;
        activityInfo.name = "SearchActivity";
        info.activityInfo = activityInfo;
        mPackageManager.addResolveInfoForIntent(searchIntent, info);
    }

    private Toolbar createSearchToolbar() {
        final Toolbar toolbar = new Toolbar(mActivity);
        // This ensures navigationView is created.
        toolbar.setNavigationContentDescription("test");
        return toolbar;
    }

    private void clickToolbarAndVerifySearchLaunch(Toolbar toolbar) {
        // Perform a click to start the search activity and verify the launch intent.
        toolbar.performClick();

        // Verify the launch intent and that the activity is started with the activity controller.
        final Intent launchIntent = Shadows.shadowOf(mActivity).getNextStartedActivity();
        assertThat(launchIntent.getAction()).isEqualTo(Settings.ACTION_APP_SEARCH_SETTINGS);
        assertThat(launchIntent.getComponent().getClassName()).isEqualTo("SearchActivity");
    }

    @Test
    @Config(
            shadows = {
                ShadowUtils.class,
                ShadowActivityEmbeddingUtils.class,
                ShadowRuleController.class
            })
    public void initSearchToolbar_searchInPrimaryPane_startActivityWithController() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        setupSearchIntentResolveInfo();
        final Toolbar toolbar = createSearchToolbar();

        mProvider.initSearchToolbar(mActivity, toolbar, SettingsEnums.TESTING);

        assertThat(ShadowRuleController.getAddedRules()).hasSize(1);
        clickToolbarAndVerifySearchLaunch(toolbar);
    }

    @Test
    @Config(
            shadows = {
                ShadowUtils.class,
                ShadowActivityEmbeddingUtils.class,
                ShadowRuleController.class
            })
    public void initSearchToolbar_searchInPrimaryPaneDisabled_registersRuleForSettingsHome() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(false);
        setupSearchIntentResolveInfo();
        final Toolbar toolbar = createSearchToolbar();

        mProvider.initSearchToolbar(mActivity, toolbar, SettingsEnums.TESTING);

        assertThat(ShadowRuleController.getAddedRules()).hasSize(4);
        clickToolbarAndVerifySearchLaunch(toolbar);
    }

    @Test
    @Config(shadows = {ShadowActivityEmbeddingUtils.class})
    public void searchResultTrampoline_searchInPrimaryPaneEnabled_startsActivityWithCorrectFlags() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        setupSearchIntentResolveInfo();
        // Create incoming Intent simulating a search result click from the Search UI.
        final Intent launchIntent = new Intent("android.intent.action.MAIN")
                .setClassName(mActivity.getPackageName(),
                        "com.android.settings.search.SearchResultTrampoline")
                .putExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT, "FragmentName");

        // Trigger onCreate() via the Robolectric Activity controller to perform intent routing.
        final SearchResultTrampoline trampoline =
                Robolectric.buildActivity(SearchResultTrampoline.class, launchIntent)
                        .create()
                        .get();

        // Retrieve the outgoing Intent and verify target flags are attached.
        final Intent actualStartedIntent = Shadows.shadowOf(trampoline).getNextStartedActivity();
        assertThat(actualStartedIntent).isNotNull();
        assertThat(actualStartedIntent.getBooleanExtra(
                SettingsActivity.EXTRA_IS_SECOND_LAYER_PAGE, false)).isTrue();
    }

    @Test
    @Config(shadows = {ShadowActivityEmbeddingUtils.class})
    public void searchResultTrampoline_withHighlightMenuKey_shouldSyncHighlightKey() {
        ShadowActivityEmbeddingUtils.setIsEmbeddingActivityEnabled(true);
        ShadowActivityEmbeddingUtils.setIsSearchInPrimaryPaneEnabled(true);
        setupSearchIntentResolveInfo();
        final Intent launchIntent = new Intent("android.intent.action.MAIN")
                .setClassName(mActivity.getPackageName(),
                        "com.android.settings.search.SearchResultTrampoline")
                .putExtra(
                        android.provider.Settings
                                .EXTRA_SETTINGS_EMBEDDED_DEEP_LINK_INTENT_URI,
                        "content://test")
                .putExtra(
                        android.provider.Settings
                                .EXTRA_SETTINGS_EMBEDDED_DEEP_LINK_HIGHLIGHT_MENU_KEY,
                        "test_menu_key");
        final com.android.settings.search.SearchResultTrampoline trampoline =
                org.robolectric.Robolectric.buildActivity(
                        com.android.settings.search.SearchResultTrampoline.class, launchIntent)
                        .create().get();

        final Intent startedIntent =
                org.robolectric.Shadows.shadowOf(trampoline).getNextStartedActivity();

        assertThat(startedIntent).isNotNull();
        assertThat(startedIntent.getStringExtra(
                android.provider.Settings.EXTRA_SETTINGS_EMBEDDED_DEEP_LINK_HIGHLIGHT_MENU_KEY))
                .isEqualTo("test_menu_key");
    }

    @Test
    @Ignore
    @Config(shadows = ShadowUtils.class)
    public void initSearchToolbar_hasResolvedInfo_shouldStartCorrectIntent() {
        setupSearchIntentResolveInfo();

        // Should not crash.
        mProvider.initSearchToolbar(mActivity, null, SettingsEnums.TESTING);

        final Toolbar toolbar = createSearchToolbar();
        mProvider.initSearchToolbar(mActivity, toolbar, SettingsEnums.TESTING);

        toolbar.performClick();

        final Intent launchIntent = Shadows.shadowOf(mActivity).getNextStartedActivity();

        assertThat(launchIntent.getAction()).isEqualTo(Settings.ACTION_APP_SEARCH_SETTINGS);
    }

    @Test
    @Config(shadows = ShadowUtils.class)
    public void initSearchToolbar_noResolvedInfo_shouldNotStartActivity() {
        final Toolbar toolbar = createSearchToolbar();
        mProvider.initSearchToolbar(mActivity, toolbar, SettingsEnums.TESTING);

        toolbar.performClick();

        assertThat(Shadows.shadowOf(mActivity).getNextStartedActivity()).isNull();
    }

    @Test
    public void initSearchToolbar_deviceNotProvisioned_shouldNotCreateSearchBar() {
        final Toolbar toolbar = createSearchToolbar();

        Settings.Global.putInt(mActivity.getContentResolver(),
                Settings.Global.DEVICE_PROVISIONED, 0);

        toolbar.performClick();

        assertThat(Shadows.shadowOf(mActivity).getNextStartedActivity()).isNull();
    }

    @Test
    public void buildSearchIntent_shouldIncludeReferrer() {
        final Intent searchIntent = mProvider.buildSearchIntent(mActivity, SettingsEnums.TESTING);
        final Uri referrer = searchIntent.getParcelableExtra(Intent.EXTRA_REFERRER);

        assertThat(referrer.toString()).isEqualTo(
                "android-app://" + mActivity.getPackageName() + "/" + SettingsEnums.TESTING);
    }

    @Test(expected = IllegalArgumentException.class)
    public void verifyLaunchSearchResultPageCaller_emptyCaller_shouldCrash() {
        mProvider.verifyLaunchSearchResultPageCaller(mActivity, "");
    }

    @Test(expected = SecurityException.class)
    public void verifyLaunchSearchResultPageCaller_badCaller_shouldCrash() {
        final String packageName = "pkg";

        mProvider.verifyLaunchSearchResultPageCaller(mActivity, packageName);
    }

    @Test
    public void verifyLaunchSearchResultPageCaller_settingsCaller_shouldNotCrash() {
        final String packageName = mActivity.getPackageName();

        mProvider.verifyLaunchSearchResultPageCaller(mActivity, packageName);
    }

    @Test
    public void verifyLaunchSearchResultPageCaller_settingsIntelligenceCaller_shouldNotCrash() {
        final String packageName = mProvider.getSettingsIntelligencePkgName(mActivity);

        mProvider.verifyLaunchSearchResultPageCaller(mActivity, packageName);
    }
}
