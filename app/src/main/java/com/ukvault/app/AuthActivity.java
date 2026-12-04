package com.ukvault.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.content.DialogInterface;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The lock chain: PIN, then fingerprint or face scans, then a slide, then a final face or biometric check. */
public class AuthActivity extends Activity {
    private static final int PIN = 0, SCAN = 1, SLIDE = 2, FACE = 3;

    private final List<int[]> plan = new ArrayList<>(); // {type, number}
    private int at;
    private int wrong;
    private FrameLayout stage;
    private LinearLayout bar;
    private TextView title, sub;
    private CancellationSignal cs;
    private FaceCheck face;
    private boolean ended;
    private boolean trustAsked;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.secure(this, getWindow());
        if (Build.VERSION.SDK_INT >= 33) {
            try { setRecentsScreenshotEnabled(false); } catch (Throwable ignored) { }
        }
        Session.unlocked = false;

        boolean bio = hasBio();
        int scans = Store.num(this, "scans", 2);
        plan.add(new int[]{PIN, 0});
        if (bio) for (int i = 1; i <= scans; i++) plan.add(new int[]{SCAN, i});
        if (Store.bool(this, "slide", true)) plan.add(new int[]{SLIDE, 0});
        if (Store.bool(this, "face", true) && Store.hasFace(this)) plan.add(new int[]{FACE, 0});

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 40), Ui.dp(this, 20), Ui.dp(this, 30));
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        col.addView(bar, Ui.lp(this, -2, Ui.dp(this, 4), 0, 0, 0, 26));
        title = Ui.tv(this, "", 24, Ui.TXT, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        sub = Ui.tv(this, "", 13, Ui.DIM, false);
        sub.setGravity(Gravity.CENTER);
        col.addView(sub, Ui.lp(this, -2, -2, 0, 6, 0, 18));
        stage = new FrameLayout(this);
        col.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1f));

        FrameLayout f = new FrameLayout(this);
        f.setBackground(Ui.bg());
        f.addView(col, new FrameLayout.LayoutParams(-1, -1));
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
        show();
    }

    private boolean hasBio() {
        try {
            BiometricManager m = getSystemService(BiometricManager.class);
            if (m == null) return false;
            if (Build.VERSION.SDK_INT >= 30)
                return m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS;
            return m.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable t) {
            return false;
        }
    }

    private void paintBar() {
        bar.removeAllViews();
        for (int i = 0; i < plan.size(); i++) {
            View v = new View(this);
            v.setBackground(i < at ? Ui.accent(this, 2) : Ui.glass(this, 2, false));
            if (i == at) v.setAlpha(0.85f);
            bar.addView(v, Ui.lp(this, Ui.dp(this, 34), Ui.dp(this, 4), 4, 0, 4, 0));
        }
    }

    private void show() {
        if (ended) return;
        stopFace();
        stage.removeAllViews();
        paintBar();
        int[] s = plan.get(at);
        if (s[0] == PIN) showPin();
        else if (s[0] == SCAN) showScan("Scan " + s[1] + " of " + countScans(), "Use your fingerprint.");
        else if (s[0] == SLIDE) showSlide();
        else showFace();
    }

    private int countScans() {
        int n = 0;
        for (int[] p : plan) if (p[0] == SCAN) n++;
        return n;
    }

    private void next() {
        at++;
        if (at >= plan.size()) {
            ended = true;
            Session.unlocked = true;
            Bio.ensure(this);
            startActivity(new Intent(this, VaultActivity.class));
            finish();
        } else {
            show();
        }
    }

    private void showPin() {
        title.setText("Enter PIN");
        sub.setText("");
        final Ui.PinPad pad = new Ui.PinPad(this);
        pad.setCb(new Ui.PinPad.Cb() {
            @Override
            public void ok(String pin) {
                if (Store.check(AuthActivity.this, "pin", pin)) {
                    wrong = 0;
                    if (!trustAsked && Bio.changed(AuthActivity.this)) { showTrust(); return; }
                    next();
                } else if (Store.check(AuthActivity.this, "decoy", pin)) {
                    ended = true;
                    startActivity(new Intent(AuthActivity.this, DecoyActivity.class));
                    finish();
                } else {
                    wrong++;
                    pad.clear();
                    pad.shake();
                    pad.setHint("Wrong PIN", Ui.WARN);
                    buzz();
                    Intruder.snap(AuthActivity.this);
                    if (wrong >= Store.num(AuthActivity.this, "wrong", 3)) {
                        ended = true;
                        startActivity(new Intent(AuthActivity.this, DecoyActivity.class));
                        finish();
                    }
                }
            }
        });
        stage.addView(pad, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }

    /** A fingerprint or face was added to the phone. Ask for the PIN once more before trusting it. */
    private void showTrust() {
        trustAsked = true;
        stage.removeAllViews();
        title.setText("New fingerprint found");
        sub.setText("A fingerprint or face was added to this phone. Enter your PIN again to allow it.");
        final Ui.PinPad pad = new Ui.PinPad(this);
        pad.setCb(new Ui.PinPad.Cb() {
            @Override
            public void ok(String pin) {
                if (Store.check(AuthActivity.this, "pin", pin)) {
                    Bio.reset(AuthActivity.this);
                    next();
                } else {
                    ended = true;
                    Intruder.snap(AuthActivity.this);
                    startActivity(new Intent(AuthActivity.this, DecoyActivity.class));
                    finish();
                }
            }
        });
        stage.addView(pad, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }

    private void showScan(String t, String s) {
        title.setText(t);
        sub.setText(s);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.glass(this, 28, true));
        box.setPadding(Ui.dp(this, 30), Ui.dp(this, 40), Ui.dp(this, 30), Ui.dp(this, 40));
        Ui.Icon ic = new Ui.Icon(this, Ui.Icon.LOCK, Ui.ACC);
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)));
        final TextView msg = Ui.tv(this, "Waiting for scan", 14, Ui.DIM, false);
        box.addView(msg, Ui.lp(this, -2, -2, 0, 18, 0, 18));
        box.addView(Ui.button(this, "Scan again", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { prompt(msg); }
        }));
        stage.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        prompt(msg);
    }

    private void prompt(final TextView msg) {
        if (cs != null) { try { cs.cancel(); } catch (Throwable ignored) { } }
        cs = new CancellationSignal();
        final int myStep = at;
        try {
            BiometricPrompt.Builder bb = new BiometricPrompt.Builder(this)
                    .setTitle(title.getText())
                    .setNegativeButton("Cancel", getMainExecutor(), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) { msg.setText("Cancelled"); }
                    });
            if (Build.VERSION.SDK_INT >= 29) bb.setConfirmationRequired(true);
            if (Build.VERSION.SDK_INT >= 30)
                bb.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK);
            bb.build().authenticate(cs, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                    if (myStep == at && !ended) next();
                }

                @Override
                public void onAuthenticationError(int code, CharSequence m) {
                    if (code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) return;
                    msg.setText(m);
                }

                @Override
                public void onAuthenticationFailed() { msg.setText("Not recognised, try again"); }
            });
        } catch (Throwable t) {
            msg.setText("Biometric check is not available");
        }
    }

    /** Face check with the front camera. */
    private void showFace() {
        title.setText("Face check");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            sub.setText("The face check needs the camera.");
            box.addView(Ui.button(this, "Allow camera", true, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Ui.askCamera(AuthActivity.this); }
            }));
            stage.addView(box, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            Ui.askCamera(this);
            return;
        }
        sub.setText("Look at the camera");
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Ui.glass(this, 28, true));
        frame.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        frame.setClipToOutline(true);
        android.view.TextureView tv = new android.view.TextureView(this);
        frame.addView(tv, new FrameLayout.LayoutParams(Ui.dp(this, 216), Ui.dp(this, 288)));
        box.addView(frame);
        stage.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        final int myStep = at;
        face = new FaceCheck(this, tv, new FaceCheck.Cb() {
            @Override
            public void status(String st) { sub.setText(st); }

            @Override
            public void passed(float[] embedding) {
                face = null;
                if (myStep != at || ended) return;
                float[] enrolled = Store.face(AuthActivity.this);
                float sim = (embedding != null && enrolled != null) ? FaceNet.similarity(embedding, enrolled) : -1f;
                if (sim >= 0.75f) {
                    next();
                } else {
                    sub.setText("Face not recognised");
                    buzz();
                    Intruder.snap(AuthActivity.this);
                    wrong++;
                    if (wrong >= Store.num(AuthActivity.this, "wrong", 3)) {
                        ended = true;
                        startActivity(new Intent(AuthActivity.this, DecoyActivity.class));
                        finish();
                    } else {
                        stage.postDelayed(new Runnable() {
                            @Override
                            public void run() { if (myStep == at && !ended) show(); }
                        }, 900);
                    }
                }
            }
        });
        face.start();
    }

    private void stopFace() {
        if (face != null) { face.stop(); face = null; }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (!ended && at < plan.size() && plan.get(at)[0] == FACE) show();
    }

    private void showSlide() {
        title.setText("Slide to continue");
        sub.setText("");
        Ui.SlideView sv = new Ui.SlideView(this);
        sv.setDone(new Ui.SlideView.Done() {
            @Override
            public void done() { next(); }
        });
        stage.addView(sv, new FrameLayout.LayoutParams(-1, Ui.dp(this, 64), Gravity.CENTER));
    }

    private void buzz() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Throwable ignored) { }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (cs != null) { try { cs.cancel(); } catch (Throwable ignored) { } }
        stopFace();
        if (!ended) { at = 0; trustAsked = false; } // leaving the screen restarts the chain from the PIN
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!ended && at == 0 && stage != null) show();
    }
}
