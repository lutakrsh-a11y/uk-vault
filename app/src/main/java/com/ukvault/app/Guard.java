package com.ukvault.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;

/** Base for every screen inside the vault: hidden from recents and screenshots, closes when locked. */
public abstract class Guard extends Activity {
    private BroadcastReceiver rcv;
    private static int started;
    /** Set before opening a system picker or permission screen, so the vault does not lock meanwhile. */
    static boolean holdLock;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (Build.VERSION.SDK_INT >= 33) {
            try { setRecentsScreenshotEnabled(false); } catch (Throwable ignored) { }
        }
        if (!Session.unlocked) {
            finish();
            return;
        }
        rcv = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) { finish(); }
        };
        IntentFilter f = new IntentFilter(Session.ACT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rcv, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(rcv, f);
    }

    protected void setBody(View content) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Ui.bg());
        f.addView(content, new FrameLayout.LayoutParams(-1, -1));
        f.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                v.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom());
                return ins;
            }
        });
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        setContentView(f);
    }

    @Override
    protected void onStart() {
        super.onStart();
        started++;
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = Math.max(0, started - 1);
        if (started == 0 && !isChangingConfigurations() && !holdLock && Store.bool(this, "lockhome", true))
            Session.lock(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        holdLock = false;
        if (!Session.unlocked) finish();
    }

    @Override
    protected void onDestroy() {
        if (rcv != null) {
            try { unregisterReceiver(rcv); } catch (Throwable ignored) { }
        }
        super.onDestroy();
    }
}
