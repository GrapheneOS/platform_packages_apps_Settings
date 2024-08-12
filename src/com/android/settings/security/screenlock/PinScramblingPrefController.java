package com.android.settings.security.screenlock;

import android.content.Context;
import android.ext.settings.PinScramblingSettings;
import android.os.UserHandle;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.ext.BoolSettingPrefController;
import com.android.settings.overlay.FeatureFactory;

public class PinScramblingPrefController extends BoolSettingPrefController {

    private final LockPatternUtils lockPatternUtils;

    static final String PREF_KEY = "scramble_pin_layout";

    public PinScramblingPrefController(Context ctx, UserHandle user) {
        super(ctx, PREF_KEY, PinScramblingSettings.PRIMARY_PIN, user);
        this.lockPatternUtils = FeatureFactory.getFeatureFactory()
                .getSecurityFeatureProvider()
                .getLockPatternUtils(ctx);
    }

    @Override
    public int getAvailabilityStatus() {
        int res = super.getAvailabilityStatus();
        if (res == AVAILABLE) {
            if (lockPatternUtils.getCredentialTypeForUser(user.getIdentifier())
                    != LockPatternUtils.CREDENTIAL_TYPE_PIN) {
                return CONDITIONALLY_UNAVAILABLE;
            }
        }
        return res;
    }
}
