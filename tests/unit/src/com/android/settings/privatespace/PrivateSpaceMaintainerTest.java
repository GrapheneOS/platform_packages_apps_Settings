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

package com.android.settings.privatespace;

import static android.os.UserManager.USER_TYPE_PROFILE_PRIVATE;
import static android.provider.Settings.Secure.LOCK_SCREEN_ALLOW_PRIVATE_NOTIFICATIONS;
import static android.provider.Settings.Secure.PRIVATE_SPACE_AUTO_LOCK;

import static com.android.settings.privatespace.PrivateSpaceMaintainer.HIDE_PRIVATE_SPACE_ENTRY_POINT_DISABLED_VAL;
import static com.android.settings.privatespace.PrivateSpaceMaintainer.HIDE_PRIVATE_SPACE_ENTRY_POINT_ENABLED_VAL;
import static com.android.settings.privatespace.PrivateSpaceMaintainer.HIDE_PRIVATE_SPACE_SENSITIVE_NOTIFICATIONS_DISABLED_VAL;
import static com.android.settings.privatespace.PrivateSpaceMaintainer.PRIVATE_SPACE_CREATE_AUTO_LOCK_VAL;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assume.assumeFalse;
import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.Manifest;
import android.app.ActivityManager;
import android.app.IActivityManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.RemoteException;
import android.os.UserHandle;
import android.os.UserManager;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.compatibility.common.util.BlockingBroadcastReceiver;
import com.android.compatibility.common.util.PollingCheck;
import com.android.settings.privatespace.PrivateSpaceMaintainer.ErrorDeletingPrivateSpace;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class PrivateSpaceMaintainerTest {
    private static final String TAG = "PSMaintainerTest";
    private Context mContext;
    private ContentResolver mContentResolver;
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    /** Required setup before a test. */
    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = ApplicationProvider.getApplicationContext();
        mContentResolver = mContext.getContentResolver();
    }

    @After
    public void tearDown() throws Exception {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
    }

    /**
     * Helper method to delete a private space and block until the system completes it. This
     * prevents OOMs and crashes by stopping the test suite until the OS finishes cleaning up the
     * profile.
     */
    private ErrorDeletingPrivateSpace deletePrivateSpaceAndWait(
            PrivateSpaceMaintainer privateSpaceMaintainer) throws Exception {
        if (!privateSpaceMaintainer.doesPrivateSpaceExist()) {
            return ErrorDeletingPrivateSpace.DELETE_PS_ERROR_NO_PRIVATE_SPACE;
        }

        ErrorDeletingPrivateSpace error = privateSpaceMaintainer.deletePrivateSpace();
        // Poll until the OS fully flushes the profile from UserManager
        waitForCondition(() -> !privateSpaceMaintainer.doesPrivateSpaceExist());
        return error;
    }

    /** Helper method to create a private space and block until the system completes it. */
    private boolean createPrivateSpaceAndWait(PrivateSpaceMaintainer privateSpaceMaintainer)
            throws Exception {
        if (privateSpaceMaintainer.doesPrivateSpaceExist()) {
            // Already exists, just run the method which will return true
            return privateSpaceMaintainer.createPrivateSpace();
        }

        boolean result = privateSpaceMaintainer.createPrivateSpace();
        if (result) {
            // Poll until the ActivityManager finishes starting the profile (max 25s)
            waitForCondition(() -> privateSpaceMaintainer.isPrivateProfileRunning());
        }
        return result;
    }

    /** Tests that {@link PrivateSpaceMaintainer#deletePrivateSpace()} deletes PS when PS exists. */
    @Test
    public void deletePrivateSpace_psExists_deletesPS() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        ErrorDeletingPrivateSpace errorDeletingPrivateSpace =
                deletePrivateSpaceAndWait(privateSpaceMaintainer);

        assertThat(errorDeletingPrivateSpace)
                .isEqualTo(ErrorDeletingPrivateSpace.DELETE_PS_ERROR_NONE);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#deletePrivateSpace()} returns error when PS does not
     * exist.
     */
    @Test
    public void deletePrivateSpace_psDoesNotExist_returnsNoPSError() throws Exception {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        ErrorDeletingPrivateSpace errorDeletingPrivateSpace =
                privateSpaceMaintainer.deletePrivateSpace();
        assertThat(errorDeletingPrivateSpace)
                .isEqualTo(ErrorDeletingPrivateSpace.DELETE_PS_ERROR_NO_PRIVATE_SPACE);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();
    }

    /** Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when PS exists creates PS. */
    @Test
    public void createPrivateSpace_psDoesNotExist_createsPS() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(createPrivateSpaceAndWait(privateSpaceMaintainer)).isTrue();
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when PS exists still returns
     * true.
     */
    @Test
    public void createPrivateSpace_psExists_returnsTrue() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(createPrivateSpaceAndWait(privateSpaceMaintainer)).isTrue();
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();
        assertThat(privateSpaceMaintainer.createPrivateSpace()).isTrue();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when no PS exists resets hide
     * PS Settings.
     */
    @Test
    public void createPrivateSpace_psDoesNotExist_resetsHidePSSettings() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        Settings.Secure.putInt(
                mContentResolver,
                Settings.Secure.HIDE_PRIVATESPACE_ENTRY_POINT,
                HIDE_PRIVATE_SPACE_ENTRY_POINT_ENABLED_VAL);

        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.getHidePrivateSpaceEntryPointSetting())
                .isEqualTo(HIDE_PRIVATE_SPACE_ENTRY_POINT_DISABLED_VAL);
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} sets the PS sensitive
     * notifications to hidden by default.
     */
    @Test
    public void createPrivateSpace_psDoesNotExist_setsDefaultPsSensitiveNotificationsValue()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();
        assertThat(getPsSensitiveNotificationsValue(privateSpaceMaintainer))
                .isEqualTo(HIDE_PRIVATE_SPACE_SENSITIVE_NOTIFICATIONS_DISABLED_VAL);
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when PS exist does not reset
     * hide PS Settings.
     */
    @Test
    public void createPrivateSpace_psExists_doesNotResetHidePSSettings() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        Settings.Secure.putInt(
                mContentResolver,
                Settings.Secure.HIDE_PRIVATESPACE_ENTRY_POINT,
                HIDE_PRIVATE_SPACE_ENTRY_POINT_ENABLED_VAL);

        privateSpaceMaintainer.createPrivateSpace();
        assertThat(privateSpaceMaintainer.getHidePrivateSpaceEntryPointSetting())
                .isEqualTo(HIDE_PRIVATE_SPACE_ENTRY_POINT_ENABLED_VAL);
    }

    @Test
    public void createPrivateSpace_psDoesNotExist_registersTheBroadcastReceiver() throws Exception {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        privateSpaceMaintainer.createPrivateSpace();
        // test that no exception is thrown, which would indicate that the receiver was registered.
        mContext.unregisterReceiver(privateSpaceMaintainer.getProfileBroadcastReceiver());
        privateSpaceMaintainer.resetBroadcastReceiver();
    }

    @Test
    public void deletePrivateSpace_psExists_unregistersTheBroadcastReceiver() throws Exception {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);

        assertThat(privateSpaceMaintainer.getProfileBroadcastReceiver()).isNull();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#lockPrivateSpace()} when PS exists and is running
     * locks the private profile.
     */
    @Test
    public void lockPrivateSpace_psExistsAndPrivateProfileRunning_locksCreatedPrivateSpace()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();
        assertThat(privateSpaceMaintainer.isPrivateProfileRunning()).isTrue();
        assertThat(privateSpaceMaintainer.isPrivateSpaceLocked()).isFalse();
        assertThat(privateSpaceMaintainer.lockPrivateSpace()).isTrue();
        assertThat(privateSpaceMaintainer.isPrivateSpaceLocked()).isTrue();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#lockPrivateSpace()} when PS exist and private
     * profile not running returns false.
     */
    @Test
    public void lockPrivateSpace_psExistsAndPrivateProfileNotRunning_returnsFalse()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();
        assertThat(privateSpaceMaintainer.isPrivateProfileRunning()).isTrue();
        IActivityManager am = ActivityManager.getService();
        try {
            am.stopProfile(privateSpaceMaintainer.getPrivateProfileHandle().getIdentifier());
        } catch (RemoteException e) {
            Assert.fail("Stop profile failed with exception " + e.getMessage());
        }
        assertThat(privateSpaceMaintainer.isPrivateProfileRunning()).isFalse();
        assertThat(privateSpaceMaintainer.lockPrivateSpace()).isFalse();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#lockPrivateSpace()} when no PS exists returns false.
     */
    @Test
    public void lockPrivateSpace_psDoesNotExist_returnsFalse() {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();
        assertThat(privateSpaceMaintainer.lockPrivateSpace()).isFalse();
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when no PS exists sets
     * USER_SETUP_COMPLETE setting.
     */
    @Test
    public void createPrivateSpace_psDoesNotExist_setsUserSetupComplete() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(getSecureUserSetupComplete()).isEqualTo(1);
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when PS exists does not change
     * USER_SETUP_COMPLETE setting.
     */
    @Test
    public void createPrivateSpace_pSExists_doesNotChangeUserSetupSetting() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(getSecureUserSetupComplete()).isEqualTo(1);
        privateSpaceMaintainer.createPrivateSpace();
        assertThat(getSecureUserSetupComplete()).isEqualTo(1);
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when no PS exists resets PS
     * auto lock Settings.
     */
    @Test
    public void createPrivateSpace_psDoesNotExist_resetsPSAutoLockSettings() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        final int autoLockOption = 2;
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        Settings.Secure.putInt(
                mContentResolver, Settings.Secure.PRIVATE_SPACE_AUTO_LOCK, autoLockOption);

        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.getPrivateSpaceAutoLockSetting())
                .isEqualTo(PRIVATE_SPACE_CREATE_AUTO_LOCK_VAL);
        assertThat(Settings.Secure.getInt(mContentResolver, PRIVATE_SPACE_AUTO_LOCK, -1))
                .isEqualTo(PRIVATE_SPACE_CREATE_AUTO_LOCK_VAL);
    }

    /**
     * Tests that {@link PrivateSpaceMaintainer#createPrivateSpace()} when PS exist does not reset
     * PS auto lock setting.
     */
    @Test
    public void createPrivateSpace_psExists_doesNotResetPSAutoLockSettings() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        final int privateSpaceAutLockValue = 1;
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        Settings.Secure.putInt(
                mContentResolver,
                Settings.Secure.PRIVATE_SPACE_AUTO_LOCK,
                privateSpaceAutLockValue);

        privateSpaceMaintainer.createPrivateSpace();
        assertThat(privateSpaceMaintainer.getPrivateSpaceAutoLockSetting())
                .isEqualTo(privateSpaceAutLockValue);
    }

    @Test
    public void isPrivateSpaceEntryPointEnabled_psExistCanAddProfileTrue_returnsTrue()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();

        assertThat(privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()).isTrue();
    }

    @Test
    public void isPrivateSpaceEntryPointEnabled_psNotExistsCanAddProfileTrue_returnsTrue()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();

        assertThat(privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()).isTrue();
    }

    @Test
    public void isPrivateSpaceEntryPointEnabled_psExistsCanAddProfileFalse_returnsTrue() {
        assumeFalse(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                spy(PrivateSpaceMaintainer.getInstance(mContext));
        when(privateSpaceMaintainer.doesPrivateSpaceExist()).thenReturn(true);

        assertThat(privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()).isTrue();
    }

    @Test
    public void isPrivateSpaceEntryPointEnabled_psNotExistsCanAddProfileFalse_returnsFalse()
            throws Exception {
        assumeFalse(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();

        assertThat(privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()).isFalse();
    }

    @Test
    public void isPrivateSpaceEntryPointEnabled_disallowAddPrivateProfile_returnsFalse()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        UserManager userManager = mContext.getSystemService(UserManager.class);
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        deletePrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();

        try {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .adoptShellPermissionIdentity(Manifest.permission.MANAGE_USERS);
            userManager.setUserRestriction(UserManager.DISALLOW_ADD_PRIVATE_PROFILE, true);
            assertThat(privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()).isFalse();
        } finally {
            userManager.setUserRestriction(UserManager.DISALLOW_ADD_PRIVATE_PROFILE, false);
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .dropShellPermissionIdentity();
        }
    }

    @Test
    public void isPrivateSpaceEntryPointEnabled_psExistsDisallowAddPrivateProfile_returnsTrue()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        UserManager userManager = mContext.getSystemService(UserManager.class);
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();

        try {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .adoptShellPermissionIdentity(Manifest.permission.MANAGE_USERS);
            userManager.setUserRestriction(UserManager.DISALLOW_ADD_PRIVATE_PROFILE, true);
            assertThat(privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()).isTrue();
        } finally {
            userManager.setUserRestriction(UserManager.DISALLOW_ADD_PRIVATE_PROFILE, false);
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .dropShellPermissionIdentity();
        }
    }

    @Test
    public void createPrivateSpace_psDoesNotExist_setsSkipFirstUseHints() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(getSecureSkipFirstUseHints()).isEqualTo(1);
    }

    @Test
    public void createPrivateSpace_psDoesNotExist_setsPrivateSpaceSettingsComponentDisabled()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(privateSpaceMaintainer.getPrivateProfileHandle()).isNotNull();
        Context privateSpaceUserContext = mContext.createContextAsUser(
                privateSpaceMaintainer.getPrivateProfileHandle(),
                /* flags */ 0);

        // Assert that private space settings launcher app icon is disabled
        ComponentName settingsComponentName = new ComponentName(privateSpaceUserContext,
                com.android.settings.Settings.class);
        int settingsComponentEnabledSetting = privateSpaceUserContext.getPackageManager()
                .getComponentEnabledSetting(settingsComponentName);
        assertThat(settingsComponentEnabledSetting)
                .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED);

        // Assert that private space settings create shortcut activity is disabled
        ComponentName shortcutPickerComponentName = new ComponentName(privateSpaceUserContext,
                com.android.settings.Settings.CreateShortcutActivity.class);
        int settingsShortcutPickerEnabledSetting = privateSpaceUserContext.getPackageManager()
                .getComponentEnabledSetting(shortcutPickerComponentName);
        assertThat(settingsShortcutPickerEnabledSetting)
                .isEqualTo(PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
    }

    @Test
    public void createPrivateSpace_pSExists_doesNotChangeSkipFirstUseHints() throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        assertThat(getSecureSkipFirstUseHints()).isEqualTo(1);
        privateSpaceMaintainer.createPrivateSpace();
        assertThat(getSecureSkipFirstUseHints()).isEqualTo(1);
    }

    private int getSecureUserSetupComplete() {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        return Settings.Secure.getIntForUser(
                mContentResolver,
                Settings.Secure.USER_SETUP_COMPLETE,
                0,
                privateSpaceMaintainer.getPrivateProfileHandle().getIdentifier());
    }

    private int getSecureSkipFirstUseHints() {
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);
        return Settings.Secure.getIntForUser(
                mContentResolver,
                Settings.Secure.SKIP_FIRST_USE_HINTS,
                0,
                privateSpaceMaintainer.getPrivateProfileHandle().getIdentifier());
    }

    private int getPsSensitiveNotificationsValue(PrivateSpaceMaintainer privateSpaceMaintainer) {
        return Settings.Secure.getIntForUser(mContentResolver,
                LOCK_SCREEN_ALLOW_PRIVATE_NOTIFICATIONS,
                /* enabled */ 1,
                privateSpaceMaintainer.getPrivateProfileHandle().getIdentifier());
    }

    @Test
    public void profileRemovedFromUserManager_privateSpaceNoLongerExists() throws Exception {
        PrivateSpaceMaintainer privateSpaceMaintainer = PrivateSpaceMaintainer.getInstance(
                mContext);
        createPrivateSpaceAndWait(privateSpaceMaintainer);
        UserHandle privateSpaceUserHandle = privateSpaceMaintainer.getPrivateProfileHandle();
        assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isTrue();
        Intent removedIntent = new Intent(Intent.ACTION_PROFILE_REMOVED);
        assertThat(privateSpaceUserHandle).isNotNull();
        final BlockingBroadcastReceiver receiver = new BlockingBroadcastReceiver(mContext,
                removedIntent.getAction());
        receiver.register();

        try {
            Objects.requireNonNull(mContext.getSystemService(UserManager.class))
                    .removeUser(privateSpaceUserHandle);

            receiver.awaitForBroadcastOrFail(TimeUnit.SECONDS.toMillis(30));

            // Poll until the profile is fully removed from UserManager
            waitForCondition(() -> !privateSpaceMaintainer.doesPrivateSpaceExist());

            assertThat(privateSpaceMaintainer.doesPrivateSpaceExist()).isFalse();
        } finally {
            receiver.unregisterQuietly();
        }
    }

    @Test
    public void profileBroadcastReceiverUnregister_notRegistered_doesNotThrowException()
            throws Exception {
        assumeTrue(mContext.getSystemService(UserManager.class).canAddMoreProfilesToUser(
                USER_TYPE_PROFILE_PRIVATE, mContext.getUserId()));
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(mContext);

        createPrivateSpaceAndWait(privateSpaceMaintainer);

        var receiver = privateSpaceMaintainer.getProfileBroadcastReceiver();
        assertThat(receiver).isNotNull();

        receiver.unregister();

        // the receiver was already unregistered so Context will throw IllegalArgumentException
        receiver.unregister();
    }

    /** Polls the condition until it is true for up to 25 seconds. */
    private void waitForCondition(Callable<Boolean> condition) throws Exception {
        PollingCheck.check("Condition not met", 25000, () -> condition.call());
    }
}
