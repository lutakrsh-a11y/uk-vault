package com.ukvault.app;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.os.PersistableBundle;

/** Owner of the private space (an Android work profile). */
public class Admin extends DeviceAdminReceiver {
    @Override
    public void onProfileProvisioningComplete(Context c, Intent i) {
        PersistableBundle b = i.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE);
        Space.setup(c, b);
    }
}
