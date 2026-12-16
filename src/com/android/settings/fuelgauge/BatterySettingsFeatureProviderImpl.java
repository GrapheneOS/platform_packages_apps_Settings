/*
 * Copyright (C) 2021 The Android Open Source Project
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

package com.android.settings.fuelgauge;

import android.content.Context;
import android.ext.power.BatteryChargeLimit;
import android.net.Uri;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.fuelgauge.batterytip.BatteryTipPolicy;
import com.android.settings.fuelgauge.batterytip.detectors.LowBatteryDetector;
import com.android.settings.fuelgauge.batterytip.tips.BatteryTip;

import java.util.List;

/** Feature provider implementation for battery settings usage. */
public class BatterySettingsFeatureProviderImpl implements BatterySettingsFeatureProvider {

    @Override
    public boolean isManufactureDateAvailable(Context context, long manufactureDateMs) {
        return manufactureDateMs > 1_609_459_200_000L; // 2021-01-01
    }

    @Override
    public boolean isFirstUseDateAvailable(Context context, long firstUseDateMs) {
        return firstUseDateMs > 1_609_459_200_000L; // 2021-01-01
    }

    @Override
    public boolean isBatteryInfoEnabled(Context context) {
        return true;
    }

    @Override
    public void addBatteryTipDetector(
            Context context,
            List<BatteryTip> batteryTips,
            BatteryInfo batteryInfo,
            BatteryTipPolicy batteryTipPolicy) {
        batteryTips.add(new LowBatteryDetector(context, batteryTipPolicy, batteryInfo).detect());
    }

    @Override
    @Nullable
    public CharSequence getWirelessChargingLabel(
            @NonNull Context context, @NonNull BatteryInfo info) {
        return null;
    }

    @Nullable
    @Override
    public CharSequence getWirelessChargingContentDescription(
            @NonNull Context context, @NonNull BatteryInfo info) {
        return null;
    }

    @Nullable
    @Override
    public CharSequence getWirelessChargingRemainingLabel(
            @NonNull Context context, long remainingTimeMs, long currentTimeMs) {
        return null;
    }

    @Override
    public boolean isChargingOptimizationMode(@NonNull Context context, boolean isLongLife) {
        return isLongLife && BatteryChargeLimit.isMotorolaDevice();
    }

    @Nullable
    @Override
    public CharSequence getChargingOptimizationRemainingLabel(
            @NonNull Context context,
            int batteryLevel,
            int pluggedStatus,
            long chargeRemainingTimeMs,
            long currentTimeMs) {
        if (!BatteryChargeLimit.isMotorolaDevice()) {
            return null;
        }
        return context.getString(
                com.android.settingslib.R.string.battery_info_status_charging_on_hold);
    }

    @Nullable
    @Override
    public CharSequence getChargingOptimizationChargeLabel(
            @NonNull Context context,
            int batteryLevel,
            String batteryPercentageString,
            long chargeRemainingTimeMs,
            long currentTimeMs) {
        if (!BatteryChargeLimit.isMotorolaDevice()) {
            return null;
        }
        return context.getString(
                com.android.settingslib.R.string.power_charging_on_hold_settings_home_page,
                batteryPercentageString);
    }

    @Override
    public boolean isForceFullCharge(@NonNull Context context) {
        return false;
    }

    @Nullable
    @Override
    public CharSequence getForceFullChargeLabel(@NonNull Context context) {
        return null;
    }

    @Nullable
    @Override
    public Uri getBatteryStatusUri() {
        if (BatteryChargeLimit.isMotorolaDevice()) {
            return Settings.Global.getUriFor(Settings.Global.BATTERY_CHARGE_LIMIT);
        }
        return null;
    }

    @Nullable
    @Override
    public CharSequence getBatteryStatusLabel(@NonNull Context context, @NonNull BatteryInfo info) {
        return null;
    }

    @Nullable
    @Override
    public CharSequence getBatteryStatusShortLabel(
            @NonNull Context context, @NonNull BatteryInfo info) {
        return null;
    }
}
