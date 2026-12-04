package com.ukvault.app;

import android.Manifest;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Guard {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.header(this, "Settings"));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 40));

        in.addView(Ui.label(this, "Unlock chain"));
        in.addView(Ui.gap(this, 8));
        in.addView(Ui.tv(this, bioStatus(), 12, bioOk() ? Ui.GOOD : Ui.WARN, false));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.tv(this, "Fingerprint scans after the PIN", 14, Ui.TXT, false));
        in.addView(Ui.gap(this, 8));
        in.addView(Ui.chips(this, new String[]{"0", "1", "2", "3"}, Store.num(this, "scans", 2), new Ui.Pick() {
            @Override
            public void on(int i) { Store.putNum(SettingsActivity.this, "scans", i); }
        }));
        in.addView(Ui.gap(this, 6));
        in.addView(Ui.tv(this, "Android only tells an app that a saved fingerprint matched, not which finger. Apps cannot save their own fingerprints.", 11, Ui.FAINT, false));
        in.addView(Ui.gap(this, 14));
        in.addView(Ui.toggle(this, "Slide to continue", Store.bool(this, "slide", true), new Ui.Pick() {
            @Override
            public void on(int i) { Store.putBool(SettingsActivity.this, "slide", i == 1); }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.toggle(this, "Face check with the front camera", Store.bool(this, "face", true), new Ui.Pick() {
            @Override
            public void on(int i) { Store.putBool(SettingsActivity.this, "face", i == 1); }
        }));
        in.addView(Ui.gap(this, 6));
        in.addView(Ui.tv(this, Store.hasFace(this)
                ? "Your face is scanned in. Only a matching face passes this step."
                : "No face scanned in yet. This step is skipped until you scan your face.", 11, Ui.FAINT, false));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, Store.hasFace(this) ? "Re-scan my face" : "Scan my face", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.askPin(SettingsActivity.this, "Current PIN", new Runnable() {
                    @Override
                    public void run() { rescanFace(); }
                });
            }
        }));

        in.addView(Ui.gap(this, 28));
        in.addView(Ui.label(this, "Protection"));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.toggle(this, "Photo after a wrong PIN", Store.bool(this, "selfie", true), new Ui.Pick() {
            @Override
            public void on(int i) {
                Store.putBool(SettingsActivity.this, "selfie", i == 1);
                if (i == 1 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
                    Ui.askCamera(SettingsActivity.this);
            }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.toggle(this, "Block screenshots and screen recording", Store.bool(this, "secure", true), new Ui.Pick() {
            @Override
            public void on(int i) {
                Store.putBool(SettingsActivity.this, "secure", i == 1);
                Ui.secure(SettingsActivity.this, getWindow());
            }
        }));
        in.addView(Ui.gap(this, 6));
        in.addView(Ui.tv(this, "When this is on, recordings of the vault show a black screen. That is the protection working.", 11, Ui.FAINT, false));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, "Allow camera", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { Ui.askCamera(SettingsActivity.this); }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.toggle(this, "Lock when I leave the vault", Store.bool(this, "lockhome", true), new Ui.Pick() {
            @Override
            public void on(int i) { Store.putBool(SettingsActivity.this, "lockhome", i == 1); }
        }));
        in.addView(Ui.gap(this, 6));
        in.addView(Ui.tv(this, "The vault always locks when the screen turns off.", 11, Ui.FAINT, false));

        in.addView(Ui.gap(this, 28));
        in.addView(Ui.label(this, "PINs"));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, "Change PIN", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { change("pin"); }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, "Change decoy PIN", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { change("decoy"); }
        }));

        in.addView(Ui.gap(this, 28));
        in.addView(Ui.label(this, "App icon"));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.toggle(this, "Hide the app icon", !iconShown(), new Ui.Pick() {
            @Override
            public void on(int i) {
                try {
                    getPackageManager().setComponentEnabledSetting(
                            new android.content.ComponentName(SettingsActivity.this, "com.ukvault.app.Launcher"),
                            i == 1 ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED : PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            PackageManager.DONT_KILL_APP);
                } catch (Throwable t) {
                    Toast.makeText(SettingsActivity.this, "Could not change the icon", Toast.LENGTH_SHORT).show();
                }
            }
        }));
        in.addView(Ui.gap(this, 6));
        in.addView(Ui.tv(this, "Add the clock widget to your home screen first. Once the icon is hidden, the widget is the way in. "
                + "To bring the icon back, turn this off.", 11, Ui.FAINT, false));
        col.addView(in);
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setBody(sv);
    }

    private boolean iconShown() {
        int st = getPackageManager().getComponentEnabledSetting(
                new android.content.ComponentName(this, "com.ukvault.app.Launcher"));
        return st != PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
    }

    private boolean bioOk() {
        try {
            BiometricManager m = getSystemService(BiometricManager.class);
            if (Build.VERSION.SDK_INT >= 30)
                return m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS;
            return m.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable t) {
            return false;
        }
    }

    private String bioStatus() {
        return bioOk() ? "A fingerprint or face is set up on this phone."
                : "No fingerprint or face is set up. The scan steps are skipped until you add one in phone Settings.";
    }

    private FaceCheck faceRescan;
    private final java.util.List<float[]> faceRescanList = new java.util.ArrayList<>();

    private void rescanFace() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Ui.askCamera(this);
            return;
        }
        faceRescanList.clear();
        final Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        Ui.secure(this, d.getWindow());
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface di) { if (faceRescan != null) { faceRescan.stop(); faceRescan = null; } }
        });
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xF2050A18);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(Ui.dp(this, 28), 0, Ui.dp(this, 28), 0);
        col.addView(Ui.label(this, "Scan your face"));
        col.addView(Ui.gap(this, 10));
        final TextView st = Ui.tv(this, "Look at the camera", 13, Ui.DIM, false);
        col.addView(st, Ui.lp(this, -2, -2, 0, 0, 0, 16));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Ui.glass(this, 28, true));
        frame.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        frame.setClipToOutline(true);
        final android.view.TextureView tv = new android.view.TextureView(this);
        frame.addView(tv, new FrameLayout.LayoutParams(Ui.dp(this, 216), Ui.dp(this, 288)));
        col.addView(frame, Ui.lp(this, Ui.dp(this, 216), Ui.dp(this, 288), 0, 0, 0, 18));
        col.addView(Ui.button(this, "Cancel", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { d.dismiss(); }
        }));
        f.addView(col, new FrameLayout.LayoutParams(-1, -1));
        d.setContentView(f);
        d.show();
        runFaceRescan(tv, st, d);
    }

    private void runFaceRescan(final android.view.TextureView tv, final TextView st, final Dialog d) {
        faceRescan = new FaceCheck(this, tv, new FaceCheck.Cb() {
            @Override
            public void status(String s) { st.setText(s); }

            @Override
            public void passed(float[] embedding) {
                faceRescan = null;
                if (embedding == null) { st.setText("Could not read your face clearly. Try again."); runFaceRescan(tv, st, d); return; }
                faceRescanList.add(embedding);
                if (faceRescanList.size() >= 3) {
                    int dim = faceRescanList.get(0).length;
                    float[] avg = new float[dim];
                    for (float[] e : faceRescanList) for (int i = 0; i < dim; i++) avg[i] += e[i];
                    double n = 0;
                    for (int i = 0; i < dim; i++) { avg[i] /= faceRescanList.size(); n += avg[i] * avg[i]; }
                    n = Math.sqrt(n);
                    if (n > 1e-6) for (int i = 0; i < dim; i++) avg[i] = (float) (avg[i] / n);
                    Store.putFace(SettingsActivity.this, avg);
                    d.dismiss();
                    Toast.makeText(SettingsActivity.this, "Face updated", Toast.LENGTH_SHORT).show();
                    recreate();
                } else {
                    st.setText("Good. Look at the camera again (" + (faceRescanList.size() + 1) + " of 3).");
                    runFaceRescan(tv, st, d);
                }
            }
        });
        faceRescan.start();
    }

    private void change(final String key) {
        Ui.askPin(this, "Current PIN", new Runnable() {
            @Override
            public void run() { enterNew(key); }
        });
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Ui.FAINT);
        e.setTextColor(Ui.TXT);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(10)});
        e.setSingleLine(true);
        e.setBackground(Ui.glass(this, 16, false));
        e.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        return e;
    }

    private void enterNew(final String key) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        Ui.secure(this, d.getWindow());
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xF2050A18);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(Ui.dp(this, 28), 0, Ui.dp(this, 28), 0);
        col.addView(Ui.label(this, key.equals("pin") ? "New PIN" : "New decoy PIN"));
        col.addView(Ui.gap(this, 16));
        final EditText a = field("4 to 10 digits");
        final EditText c = field("Repeat");
        col.addView(a, new LinearLayout.LayoutParams(-1, -2));
        col.addView(Ui.gap(this, 10));
        col.addView(c, new LinearLayout.LayoutParams(-1, -2));
        col.addView(Ui.gap(this, 18));
        col.addView(Ui.button(this, "Save", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String x = a.getText().toString(), y = c.getText().toString();
                if (x.length() < 4) { Toast.makeText(SettingsActivity.this, "At least 4 digits", Toast.LENGTH_SHORT).show(); return; }
                if (!x.equals(y)) { Toast.makeText(SettingsActivity.this, "The two PINs do not match", Toast.LENGTH_SHORT).show(); return; }
                String other = key.equals("pin") ? "decoy" : "pin";
                if (Store.check(SettingsActivity.this, other, x)) {
                    Toast.makeText(SettingsActivity.this, "The PIN and decoy PIN must differ", Toast.LENGTH_SHORT).show();
                    return;
                }
                Store.setPin(SettingsActivity.this, key, x);
                d.dismiss();
                Toast.makeText(SettingsActivity.this, "Saved", Toast.LENGTH_SHORT).show();
            }
        }));
        col.addView(Ui.gap(this, 10));
        col.addView(Ui.button(this, "Cancel", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { d.dismiss(); }
        }));
        f.addView(col, new FrameLayout.LayoutParams(-1, -1));
        d.setContentView(f);
        d.show();
    }
}
