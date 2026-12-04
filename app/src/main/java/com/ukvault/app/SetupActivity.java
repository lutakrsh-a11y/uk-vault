package com.ukvault.app;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** First run: choose the PIN and the decoy PIN with the same pad used by the lock. */
public class SetupActivity extends Activity {
    private static final String[] TITLES = {
            "Choose your PIN", "Repeat your PIN", "Choose a decoy PIN", "Repeat the decoy PIN", "Scan your face"};
    private static final String[] SUBS = {
            "4 to 10 digits. This opens your vault.",
            "Type the same PIN again.",
            "A different PIN. It opens a fake vault that only plays your decoy video.",
            "Type the same decoy PIN again.",
            "We will look at your face a few times so the vault can recognise you."};
    private static final int FACE_SCANS = 3;

    private int step;
    private String pin, decoy;
    private FaceCheck face;
    private final List<float[]> faceScans = new ArrayList<>();
    private FrameLayout stage;
    private LinearLayout bar;
    private TextView title, sub;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.secure(this, getWindow());
        if (Store.hasPin(this, "pin")) { finish(); return; }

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
        col.addView(sub, Ui.lp(this, -1, -2, 0, 8, 0, 18));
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

    private void paintBar() {
        bar.removeAllViews();
        for (int i = 0; i < 6; i++) {
            View v = new View(this);
            v.setBackground(i < step ? Ui.accent(this, 2) : Ui.glass(this, 2, false));
            bar.addView(v, Ui.lp(this, Ui.dp(this, 34), Ui.dp(this, 4), 4, 0, 4, 0));
        }
    }

    private void show() {
        stopFace();
        stage.removeAllViews();
        paintBar();
        if (step >= 5) { showDone(); return; }
        if (step == 4) { showFaceScan(); return; }
        title.setText(TITLES[step]);
        sub.setText(SUBS[step]);
        final Ui.PinPad pad = new Ui.PinPad(this);
        pad.setCb(new Ui.PinPad.Cb() {
            @Override
            public void ok(String p) {
                if (step == 0) { pin = p; step = 1; show(); }
                else if (step == 1) {
                    if (p.equals(pin)) { step = 2; show(); }
                    else { toast("The PINs do not match. Start again."); step = 0; show(); }
                } else if (step == 2) {
                    if (p.equals(pin)) { pad.clear(); pad.shake(); pad.setHint("Use a different PIN", Ui.WARN); }
                    else { decoy = p; step = 3; show(); }
                } else {
                    if (p.equals(decoy)) {
                        Store.setPin(SetupActivity.this, "pin", pin);
                        Store.setPin(SetupActivity.this, "decoy", decoy);
                        Bio.ensure(SetupActivity.this);
                        step = 4;
                        show();
                    } else { toast("The decoy PINs do not match. Try again."); step = 2; show(); }
                }
            }
        });
        stage.addView(pad, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }

    /** Scans the face a few times with the front camera, and averages them into one stored "fingerprint". */
    private void showFaceScan() {
        title.setText(TITLES[4]);
        sub.setText(faceScans.isEmpty() ? SUBS[4] : "Good. Look at the camera again (" + (faceScans.size() + 1) + " of " + FACE_SCANS + ").");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            sub.setText("The face scan needs the camera.");
            box.addView(Ui.button(this, "Allow camera", true, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Ui.askCamera(SetupActivity.this); }
            }), Ui.lp(this, -1, -2, 0, 0, 0, 12));
            box.addView(Ui.button(this, "Skip face scan", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) { skipFace(); }
            }));
            stage.addView(box, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            Ui.askCamera(this);
            return;
        }
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Ui.glass(this, 28, true));
        frame.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        frame.setClipToOutline(true);
        android.view.TextureView tv = new android.view.TextureView(this);
        frame.addView(tv, new FrameLayout.LayoutParams(Ui.dp(this, 216), Ui.dp(this, 288)));
        box.addView(frame);
        stage.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        face = new FaceCheck(this, tv, new FaceCheck.Cb() {
            @Override
            public void status(String st) { sub.setText(st); }

            @Override
            public void passed(float[] embedding) {
                face = null;
                if (embedding == null) { toast("Could not read your face clearly. Try again."); show(); return; }
                faceScans.add(embedding);
                if (faceScans.size() >= FACE_SCANS) {
                    int dim = faceScans.get(0).length;
                    float[] avg = new float[dim];
                    for (float[] e : faceScans) for (int i = 0; i < dim; i++) avg[i] += e[i];
                    double n = 0;
                    for (int i = 0; i < dim; i++) { avg[i] /= faceScans.size(); n += avg[i] * avg[i]; }
                    n = Math.sqrt(n);
                    if (n > 1e-6) for (int i = 0; i < dim; i++) avg[i] = (float) (avg[i] / n);
                    Store.putFace(SetupActivity.this, avg);
                    Store.putBool(SetupActivity.this, "face", true);
                    step = 5;
                }
                show();
            }
        });
        face.start();
    }

    private void skipFace() {
        faceScans.clear();
        Store.putBool(SetupActivity.this, "face", false);
        step = 5;
        show();
    }

    private void stopFace() {
        if (face != null) { face.stop(); face = null; }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (step == 4) show();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopFace();
    }

    private void showDone() {
        title.setText("All set");
        sub.setText("Add the UK Vault clock widget to your home screen. Tap it, then hold two fingers on the clock for 3 seconds.");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(Ui.tv(this, "Camera lets the app take a photo after a wrong PIN. You can skip it.", 13, Ui.DIM, false),
                Ui.lp(this, -2, -2, 0, 0, 0, 14));
        box.addView(Ui.button(this, "Allow camera", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { Ui.askCamera(SetupActivity.this); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 12));
        box.addView(Ui.button(this, "Finish", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 0));
        stage.addView(box, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
