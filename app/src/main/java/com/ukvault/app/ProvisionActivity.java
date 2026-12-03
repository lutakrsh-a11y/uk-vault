package com.ukvault.app;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.PersistableBundle;

/** Answers Android's setup steps while it makes the private space. No screen of its own. */
public class ProvisionActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String act = i.getAction() == null ? "" : i.getAction();
        PersistableBundle pb = i.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE);
        if ("android.app.action.GET_PROVISIONING_MODE".equals(act)) {
            Intent r = new Intent();
            r.putExtra("android.app.extra.PROVISIONING_MODE", 2); // managed profile
            if (pb != null) r.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE, pb);
            setResult(RESULT_OK, r);
        } else {
            Space.setup(this, pb);
            setResult(RESULT_OK);
        }
        finish();
    }
}
