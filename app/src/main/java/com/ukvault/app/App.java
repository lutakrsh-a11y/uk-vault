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

    /** Opens when the app engine has finished starting in the vault's own process. */
    static final java.util.concurrent.CountDownLatch engineReady = new java.util.concurrent.CountDownLatch(1);

    /** Waits for the engine. Call only off the main thread. */
    static void waitEngine() {
        try { engineReady.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        boolean main;
        try {
            main = BlackBoxCore.get().isMainProcess();
        } catch (Throwable t) {
            main = true;
        }
        if (!main) {
            // engine processes and private apps: the engine must be ready before anything runs, and the vault logic stays out
            try { BlackBoxCore.get().doCreate(); } catch (Throwable ignored) { }
            return;
        }
        // In the vault's own process the engine starts in the background, so the clock and the lock never wait for it.
        new Thread(new Runnable() {
            @Override
            public void run() {
                try { BlackBoxCore.get().doCreate(); } catch (Throwable ignored) { }
                engineReady.countDown();
            }
        }, "engine-start").start();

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
                waitEngine();
                try {
                    List<ApplicationInfo> l = BlackBoxCore.get().getInstalledApplications(0, 0);
                    for (ApplicationInfo ai : l) BlackBoxCore.get().stopPackage(ai.packageName, 0);
                } catch (Throwable ignored) { }
            }
        }).start();
    }
}
