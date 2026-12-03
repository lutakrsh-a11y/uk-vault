package com.ukvault.app;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                Session.lock(c);
                if (Space.inside(c)) Space.rehide(c);
            }
        };
        // On the normal phone the order screen must not answer, or Android would ask which copy to use.
        if (!Space.inside(this)) {
            try {
                getPackageManager().setComponentEnabledSetting(new android.content.ComponentName(this, SpaceActivity.class),
                        android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP);
            } catch (Throwable ignored) { }
        }
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(r, f);
    }
}
