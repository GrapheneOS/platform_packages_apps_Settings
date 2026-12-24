package com.android.settings.network;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.ext.PackageId;
import android.os.PowerManager;
import android.os.UserHandle;
import android.permission.PermissionManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.telephony.UiccCardInfo;

import androidx.annotation.VisibleForTesting;

import com.android.settings.R;
import com.android.settings.ext.AbstractTogglePrefController;
import com.android.settings.ext.ExtSettingControllerHelper;

import java.util.List;

import static java.util.Objects.requireNonNull;

public class GoogleEuiccLpaController extends AbstractTogglePrefController {
    private static final String PKG_NAME = PackageId.G_EUICC_LPA_NAME;

    private final PackageManager packageManager;
    private final boolean isPresent;

    public GoogleEuiccLpaController(Context context, String key) {
        super(context, key);
        packageManager = context.getPackageManager();

        boolean isPresent = false;
        try {
            var ai = packageManager.getApplicationInfo(PKG_NAME, 0);
            isPresent = ai.isSystemApp();
        } catch (PackageManager.NameNotFoundException ignored) {}

        this.isPresent = isPresent;
    }

    @Override
    public boolean isChecked() {
        try {
            return isPresent && packageManager.getApplicationInfo(PKG_NAME, 0).enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    public int getAvailabilityStatus() {
        if (!isPresent) {
            return UNSUPPORTED_ON_DEVICE;
        }
        return ExtSettingControllerHelper.getGlobalSettingAvailability(mContext);
    }
    
    private void setEnabled(boolean isEnabled) {
        String pkg = PKG_NAME;

        if (isEnabled) {
            var permManager = mContext.getSystemService(PermissionManager.class);
            UserHandle user = mContext.getUser();

            String perm = Manifest.permission.CAMERA;
            permManager.revokeRuntimePermission(pkg, perm, user, null);
            // Previously, Camera permission was auto-granted with the FLAG_PERMISSION_SYSTEM_FIXED,
            // which made it unchangeable by the user.
            // Removing FLAG_PERMISSION_USER_FIXED is needed to make sure that the app is always
            // able to show a permission request dialog after being enabled
            int permFlagsToRemove = PackageManager.FLAG_PERMISSION_SYSTEM_FIXED
                    | PackageManager.FLAG_PERMISSION_USER_FIXED;
            permManager.updatePermissionFlags(pkg, perm, permFlagsToRemove, 0, user);
        }

        var powerManager = requireNonNull(mContext.getSystemService(PowerManager.class));

        int ces = isEnabled ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED :
                              PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        packageManager.setApplicationEnabledSetting(pkg, ces, 0);

        // Reboot is required in both cases:
        // - OS code doesn't expect LPA to become unavailable at runtime and starts to poll for it
        // with a high frequency
        // - EuiccGoogle performs initialization in response to "(locked) boot completed" broadcasts
        // - also, if current boot count is 1 (i.e. if this is the first boot), EuiccGoogle expects to
        // be interacted with by Google's SetupWizard. Boot count will be at least 2 after reboot.
        powerManager.reboot(null);
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        var b = new AlertDialog.Builder(mContext);

        if (!isChecked && hasEsims()) {
            b.setTitle(R.string.g_euicc_lpa_esims_present_dialog_title);
            b.setMessage(R.string.g_euicc_lpa_esims_present_dialog_msg);
            b.setPositiveButton(android.R.string.ok, null);
            b.show();
            return false;
        }

        int msg;
        int btnText;
        if (isChecked) {
            msg = R.string.g_euicc_lpa_enable_dialog_msg;
            btnText = R.string.g_euicc_lpa_restart_button;
        } else {
            b.setTitle(R.string.g_euicc_lpa_disable_dialog_title);
            msg = R.string.g_euicc_lpa_disable_dialog_msg;
            btnText = R.string.g_euicc_lpa_proceed_button;
        }

        b.setMessage(msg);
        b.setPositiveButton(btnText, (d, btn) -> setEnabled(isChecked));
        b.show();

        return false;
    }

    // eSIMs can't be turned off or removed without eUICC LPA, including a locked eSIM from the
    // lockscreen, which makes the device unusable if the eSIM PIN and PUK are forgotten
    private boolean hasEsims() {
        var subManager = requireNonNull(mContext.getSystemService(SubscriptionManager.class));
        var telManager = requireNonNull(mContext.getSystemService(TelephonyManager.class));
        var subs = subManager.getAvailableSubscriptionInfoList();
        return subs != null && hasEsims(subs, telManager.getUiccCardsInfo());
    }

    // SubscriptionInfo.isEmbedded() is set only by eUICC LPA, it might not be set yet for active
    // eSIMs after eUICC LPA is enabled for the first time
    @VisibleForTesting
    static boolean hasEsims(List<SubscriptionInfo> subs, List<UiccCardInfo> cards) {
        return subs.stream().anyMatch(sub -> sub.isEmbedded()
                || (sub.getCardId() > TelephonyManager.UNSUPPORTED_CARD_ID
                        && cards.stream().anyMatch(card -> card.isEuicc()
                                && card.getCardId() == sub.getCardId())));
    }
}
