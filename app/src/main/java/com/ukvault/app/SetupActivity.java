package com.ukvault.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** First run: choose the PIN and the decoy PIN with the same pad used by the lock. */
public class SetupActivity extends Activity {
    private static final String[] TITLES = {"Choose your PIN", "Repeat your PIN", "Choose a decoy PIN", "Repeat the decoy PIN"};
    private static final String[] SUBS = {
            "4 to 10 digits. This opens your vault.",
            "Type the same PIN again.",
            "A different PIN. It opens a fake vault that only plays your decoy video.",
            "Type the same decoy PIN again."};

    private int step;
    private String pin, decoy;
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
        for (int i = 0; i < 5; i++) {
            View v = new View(this);
            v.setBackground(i < step ? Ui.accent(this, 2) : Ui.glass(this, 2, false));
            bar.addView(v, Ui.lp(this, Ui.dp(this, 34), Ui.dp(this, 4), 4, 0, 4, 0));
        }
    }

    private void show() {
        stage.removeAllViews();
        paintBar();
        if (step >= 4) { showDone(); return; }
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
