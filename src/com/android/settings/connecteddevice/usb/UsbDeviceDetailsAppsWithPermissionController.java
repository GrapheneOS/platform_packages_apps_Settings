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

package com.android.settings.connecteddevice.usb;

import android.annotation.Nullable;
import android.app.Application;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.hardware.usb.UsbDevice;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

import com.android.internal.annotations.Initializer;
import com.android.internal.annotations.VisibleForTesting;
import com.android.settings.R;
import com.android.settingslib.applications.AppUtils;
import com.android.settingslib.applications.ApplicationsState;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.AppPreference;
import com.android.settingslib.widget.LayoutPreference;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Manages the list of applications with permission to access a specific {@link UsbDevice}. */
public class UsbDeviceDetailsAppsWithPermissionController extends UsbDeviceDetailsController
        implements ApplicationsState.Callbacks {
    private static final String KEY_USB_DEVICE_DETAILS_APPS_WITH_PERMISSION =
            "usb_device_details_apps_with_permission";
    private static final String KEY_USB_DEVICE_DETAILS_EMPTY_APPS_LIST_WITH_PERMISSION =
            "usb_device_details_empty_apps_list_with_permission";
    private static final String KEY_USB_DEVICE_DETAILS_APP_PREFIX = "usb_device_details_app_";

    private static class UsbPermissionAppFilter implements ApplicationsState.AppFilter {
        private volatile Set<String> mPackagesWithPermission = new HashSet<>();

        private void setPackages(@NonNull Collection<String> packages) {
            mPackagesWithPermission = new HashSet<>(packages);
        }

        @Override
        public void init() {}

        @Override
        public boolean filterApp(ApplicationsState.AppEntry info) {
            if (info == null || info.info == null) {
                return false;
            }

            return mPackagesWithPermission.contains(info.info.packageName);
        }
    }

    @VisibleForTesting
    static String createAppPreferenceKey(@NonNull String packageName, int uid) {
        return KEY_USB_DEVICE_DETAILS_APP_PREFIX + packageName + '_' + uid;
    }

    private final UsbPermissionAppFilter mPermissionFilter = new UsbPermissionAppFilter();
    private final ApplicationsState mApplicationsState;
    private final ApplicationsState.Session mApplicationsStateSession;

    @Nullable private LayoutPreference mEmptyListPreference = null;
    private Map<String, AppPreference> mKeyToAppPreference = new HashMap<>();
    private boolean mIsLastStateEmptyList = false;

    private PreferenceCategory mPreferenceCategory;

    public UsbDeviceDetailsAppsWithPermissionController(
            @NonNull Context context,
            @NonNull UsbDeviceDetailsFragment fragment,
            @NonNull UsbBackend usbBackend,
            @NonNull UsbDevice usbDevice) {
        super(context, fragment, usbBackend, usbDevice);

        mApplicationsState =
                ApplicationsState.getInstance((Application) mContext.getApplicationContext());
        mApplicationsStateSession =
                mApplicationsState.newSession(this, mFragment.getSettingsLifecycle());
    }

    @Override
    @Initializer
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);

        mPreferenceCategory = screen.findPreference(getPreferenceKey());
        if (mPreferenceCategory == null) {
            return;
        }

        mPreferenceCategory.setOrderingAsAdded(false);
    }

    private void refreshAppList() {
        if (mPreferenceCategory == null) {
            return;
        }

        // TODO(b/494209201): We don't need to call this every time when {@code
        // UsbManager.ACTION_USB_PERMISSION_CHANGED} is added.
        final List<String> packagesWithPermission =
                mUsbBackend.getPackagesWithPermission(mUsbDevice);
        if (packagesWithPermission.isEmpty()) {
            showEmptyListPreference();
            return;
        }

        mPermissionFilter.setPackages(packagesWithPermission);
        mApplicationsStateSession.rebuild(mPermissionFilter, ApplicationsState.ALPHA_COMPARATOR);
    }

    private void showEmptyListPreference() {
        // The empty preference is already visible.
        if (mPreferenceCategory.findPreference(
                        KEY_USB_DEVICE_DETAILS_EMPTY_APPS_LIST_WITH_PERMISSION)
                != null) {
            return;
        }

        if (mEmptyListPreference == null) {
            mEmptyListPreference = new LayoutPreference(mContext, R.layout.preference_empty_list);
            mEmptyListPreference.setSelectable(false);
            mEmptyListPreference.setKey(KEY_USB_DEVICE_DETAILS_EMPTY_APPS_LIST_WITH_PERMISSION);

            final TextView titleView = mEmptyListPreference.findViewById(android.R.id.title);
            if (titleView != null) {
                titleView.setText(R.string.usb_device_details_no_apps_with_permission);
            }
        }

        mPreferenceCategory.removeAll();
        mPreferenceCategory.setTitle(null);
        mPreferenceCategory.addPreference(mEmptyListPreference);

        mKeyToAppPreference.clear();
        mIsLastStateEmptyList = true;
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    private void updateIcon(
            @NonNull Preference preference, @NonNull ApplicationsState.AppEntry appEntry) {
        synchronized (appEntry) {
            final Drawable cachedIcon = AppUtils.getIconFromCache(appEntry);
            if (cachedIcon != null && appEntry.mounted) {
                preference.setIcon(cachedIcon);
            } else {
                ThreadUtils.postOnBackgroundThread(
                        () -> {
                            final Drawable icon = AppUtils.getIcon(mContext, appEntry);
                            if (icon != null) {
                                ThreadUtils.postOnMainThread(() -> preference.setIcon(icon));
                            }
                        });
            }
        }
    }

    private AppPreference createAppPreference(@NonNull ApplicationsState.AppEntry appEntry) {
        final AppPreference preference = new AppPreference(mContext);
        preference.setTitle(appEntry.label);
        updateIcon(preference, appEntry);
        // TODO(b/494201974): Add a summary if this app opens automatically when this device
        // is connected.
        preference.setKey(createAppPreferenceKey(appEntry.info.packageName, appEntry.info.uid));

        // TODO(b/494208612): Add a button to revoke permission.
        preference.setOnPreferenceClickListener(
                (Preference p) -> {
                    mUsbBackend.revokeDevicePermission(mUsbDevice, appEntry.info.packageName);

                    // TODO(b/494209201): Temporary workaround: Remove this once listener
                    // for {@code UsbManager.ACTION_USB_PERMISSION_CHANGED} will be added.
                    refreshAppList();

                    return true;
                });

        return preference;
    }

    private void showAppPreferences(@NonNull List<ApplicationsState.AppEntry> apps) {
        final HashMap<String, AppPreference> newKeyToAppPreference = new HashMap<>();

        for (final ApplicationsState.AppEntry appEntry : apps) {
            if (appEntry == null || appEntry.info == null || appEntry.info.packageName == null) {
                continue;
            }

            final String preferenceKey =
                    createAppPreferenceKey(appEntry.info.packageName, appEntry.info.uid);

            AppPreference preference = mKeyToAppPreference.get(preferenceKey);
            if (preference == null) {
                preference = createAppPreference(appEntry);

                // Set title and remove EmptyListPreference. Kept inside the loop to avoid UI
                // flickering.
                if (mIsLastStateEmptyList) {
                    mPreferenceCategory.removePreference(mEmptyListPreference);
                }
                if (mPreferenceCategory.getPreferenceCount() == 0) {
                    mPreferenceCategory.setTitle(R.string.usb_device_details_apps_with_permission);
                }

                mPreferenceCategory.addPreference(preference);
                mIsLastStateEmptyList = false;
            }

            newKeyToAppPreference.put(preferenceKey, preference);
        }

        for (final Map.Entry<String, AppPreference> entry : mKeyToAppPreference.entrySet()) {
            if (!newKeyToAppPreference.containsKey(entry.getKey())) {
                mPreferenceCategory.removePreference(entry.getValue());
            }
        }

        mKeyToAppPreference = newKeyToAppPreference;

        // Fallback in case all app entries are null or lack information.
        if (mKeyToAppPreference.isEmpty()) {
            showEmptyListPreference();
        }
    }

    @Override
    public String getPreferenceKey() {
        return KEY_USB_DEVICE_DETAILS_APPS_WITH_PERMISSION;
    }

    @Override
    public void onRebuildComplete(ArrayList<ApplicationsState.AppEntry> apps) {
        if (apps == null || apps.isEmpty()) {
            showEmptyListPreference();
        } else {
            AppUtils.preloadTopIcons(
                    mContext,
                    apps,
                    mContext.getResources().getInteger(R.integer.config_num_visible_app_icons));
            showAppPreferences(apps);
        }
    }

    @Override
    public void onPackageListChanged() {
        refreshAppList();
    }

    @Override
    public void onLoadEntriesCompleted() {
        refreshAppList();
    }

    // Unused ApplicationsState.Callbacks

    @Override
    public void onPackageIconChanged() {
        // We ensure icons are loaded when their item is displayed.
        // However, there can be an issue when the app icon is updated in the background;
        // if the user is still on the page, they may see a stale icon.
    }

    @Override
    public void onRunningStateChanged(boolean running) {}

    @Override
    public void onPackageSizeChanged(String packageName) {}

    @Override
    public void onAllSizesComputed() {}

    @Override
    public void onLauncherInfoChanged() {}
}
