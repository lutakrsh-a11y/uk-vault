package com.ukvault.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** A plain clock. Hold two fingers on the screen for 3 seconds to start the unlock chain. Single taps do nothing. */
public class HomeActivity extends Activity {
    private TextView setupBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.bg());
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                v.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom());
                return ins;
            }
        });

        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.CENTER_HORIZONTAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(78);
        time.setTextColor(Ui.TXT);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
        time.setIncludeFontPadding(false);
        time.setGravity(Gravity.CENTER);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(15);
        date.setTextColor(Ui.DIM);
        date.setLetterSpacing(0.1f);
        date.setGravity(Gravity.CENTER);
        clockBox.addView(time);
        clockBox.addView(date);
        clockBox.setPadding(Ui.dp(this, 40), Ui.dp(this, 40), Ui.dp(this, 40), Ui.dp(this, 40));
        root.addView(clockBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        setupBtn = Ui.button(this, "Set up UK Vault", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { startActivity(new Intent(HomeActivity.this, SetupActivity.class)); }
        });
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sp.bottomMargin = Ui.dp(this, 60);
        root.addView(setupBtn, sp);
        setContentView(root);
    }

    private final android.os.Handler hd = new android.os.Handler(android.os.Looper.getMainLooper());
    private final float[] start = new float[4];
    private boolean armed;
    private long armedAt;
    private static final long HOLD_MS = 3000;
    private final Runnable fire = new Runnable() {
        @Override
        public void run() {
            armed = false;
            buzz();
            openAuth();
        }
    };

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        int a = e.getActionMasked();
        if (a == android.view.MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2) {
            for (int i = 0; i < 2; i++) { start[i * 2] = e.getX(i); start[i * 2 + 1] = e.getY(i); }
            armed = true;
            armedAt = android.os.SystemClock.uptimeMillis();
            hd.removeCallbacks(fire);
            hd.postDelayed(fire, HOLD_MS);
        } else if (a == android.view.MotionEvent.ACTION_MOVE && armed) {
            if (android.os.SystemClock.uptimeMillis() - armedAt >= HOLD_MS) { hd.removeCallbacks(fire); fire.run(); return true; }
            float lim = Ui.dp(this, 90);
            if (e.getPointerCount() != 2) disarm();
            else for (int i = 0; i < 2; i++)
                if (Math.abs(e.getX(i) - start[i * 2]) > lim || Math.abs(e.getY(i) - start[i * 2 + 1]) > lim) { disarm(); break; }
        } else if (a == android.view.MotionEvent.ACTION_POINTER_DOWN
                || a == android.view.MotionEvent.ACTION_POINTER_UP
                || a == android.view.MotionEvent.ACTION_UP
                || a == android.view.MotionEvent.ACTION_CANCEL) {
            disarm();
        }
        return super.dispatchTouchEvent(e);
    }

    private void disarm() {
        armed = false;
        hd.removeCallbacks(fire);
    }

    @Override
    protected void onPause() {
        super.onPause();
        disarm();
    }

    private void buzz() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Throwable ignored) { }
    }

    private void openAuth() {
        if (!Store.hasPin(this, "pin")) startActivity(new Intent(this, SetupActivity.class));
        else startActivity(new Intent(this, AuthActivity.class));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (setupBtn != null) setupBtn.setVisibility(Store.hasPin(this, "pin") ? View.GONE : View.VISIBLE);
    }
}
