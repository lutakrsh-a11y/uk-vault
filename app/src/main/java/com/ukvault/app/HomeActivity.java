package com.ukvault.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** The first screen of the app: a plain clock. The vault opens with a secret gesture. */
public class HomeActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout clockBox;
    private TextView setupBtn;
    private GestureDetector gd;
    private boolean armed;
    private final float[] sx = new float[3], sy = new float[3];
    private int taps, slop;
    private long lastTap;

    private final Runnable trig = new Runnable() {
        @Override
        public void run() {
            armed = false;
            buzz();
            openAuth();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        slop = Ui.dp(this, 40);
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

        clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.CENTER_HORIZONTAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(78);
        time.setTextColor(Ui.TXT);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
        time.setIncludeFontPadding(false);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(15);
        date.setTextColor(Ui.DIM);
        date.setLetterSpacing(0.1f);
        clockBox.addView(time);
        clockBox.addView(date);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        root.addView(clockBox, cp);

        setupBtn = Ui.button(this, "Set up UK Vault", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { startActivity(new Intent(HomeActivity.this, SetupActivity.class)); }
        });
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sp.bottomMargin = Ui.dp(this, 60);
        root.addView(setupBtn, sp);

        gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) { return true; }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                if (inClock(e.getX(), e.getY())) {
                    long n = SystemClock.uptimeMillis();
                    if (n - lastTap > 900) taps = 0;
                    lastTap = n;
                    if (++taps >= 7) {
                        taps = 0;
                        buzz();
                        openAuth();
                    }
                }
                return true;
            }
        });
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) { return touch(e); }
        });
        setContentView(root);
    }

    private boolean inClock(float x, float y) {
        Rect r = new Rect();
        clockBox.getHitRect(r);
        int m = Ui.dp(this, 60);
        r.inset(-m, -m);
        return r.contains((int) x, (int) y);
    }

    private boolean touch(MotionEvent e) {
        gd.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 3 && inClock(e.getX(0), e.getY(0)) && inClock(e.getX(1), e.getY(1))
                        && inClock(e.getX(2), e.getY(2))) {
                    for (int i = 0; i < 3; i++) { sx[i] = e.getX(i); sy[i] = e.getY(i); }
                    armed = true;
                    h.removeCallbacks(trig);
                    h.postDelayed(trig, 3000);
                } else {
                    cancel();
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (armed) {
                    if (e.getPointerCount() != 3) {
                        cancel();
                    } else {
                        for (int i = 0; i < 3; i++) {
                            if (Math.abs(e.getX(i) - sx[i]) > slop || Math.abs(e.getY(i) - sy[i]) > slop) {
                                cancel();
                                break;
                            }
                        }
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                cancel();
                break;
            default:
                break;
        }
        return true;
    }

    private void cancel() {
        armed = false;
        h.removeCallbacks(trig);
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
        setupBtn.setVisibility(Store.hasPin(this, "pin") ? View.GONE : View.VISIBLE);
        if (Session.unlocked && Store.bool(this, "lockhome", true)) Session.lock(this);
    }

    @Override
    protected void onPause() {
        cancel();
        super.onPause();
    }
}
