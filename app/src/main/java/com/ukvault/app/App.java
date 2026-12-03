package com.ukvault.app;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.os.Build;

import java.util.List;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.configuration.ClientConfiguration;

public class App extends Application {
    @Override
    protected void attachBaseContext(final Context base) {
        super.attachBaseContext(base);
        // The app engine that runs private apps inside the vault. It must start before anything else.
        try {
            BlackBoxCore.get().closeCodeInit();
        } catch (Throwable ignored) { }
        try {
            BlackBoxCore.get().onBeforeMainApplicationAttach(this, base);
        } catch (Throwable ignored) { }
        try {
            BlackBoxCore.get().doAttachBaseContext(base, new ClientConfiguration() {
                @Override
                public String getHostPackageName() { return base.getPackageName(); }
            });
        } catch (Throwable ignored) { }
        try {
            BlackBoxCore.get().onAfterMainApplicationAttach(this, base);
        } catch (Throwable ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            BlackBoxCore.get().doCreate();
        } catch (Throwable ignored) { }
        boolean main;
        try {
            main = BlackBoxCore.get().isMainProcess();
        } catch (Throwable t) {
            main = true;
        }
        if (!main) return; // engine processes and private apps do not run the vault's own logic

        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                Session.lock(c);
                stopPrivateApps();
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(r, f);
    }

    /** Closes every private app when the screen turns off, so nothing is left open behind the lock. */
    static void stopPrivateApps() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<ApplicationInfo> l = BlackBoxCore.get().getInstalledApplications(0, 0);
                    for (ApplicationInfo ai : l) BlackBoxCore.get().stopPackage(ai.packageName, 0);
                } catch (Throwable ignored) { }
            }
        }).start();
    }
}
