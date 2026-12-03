package com.ukvault.app;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.InputFilter;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** First run: choose the PIN and the decoy PIN. */
public class SetupActivity extends Activity {
    private EditText pin, pin2, dpin, dpin2;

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

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        if (Store.hasPin(this, "pin")) { finish(); return; }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22), Ui.dp(this, 40));
        col.addView(Ui.header(this, "Set up"));
        col.addView(Ui.tv(this, "Your PIN", 22, Ui.TXT, true));
        col.addView(Ui.gap(this, 4));
        col.addView(Ui.tv(this, "4 to 10 digits. This opens your vault.", 13, Ui.DIM, false));
        col.addView(Ui.gap(this, 12));
        pin = field("PIN");
        pin2 = field("Repeat PIN");
        col.addView(pin);
        col.addView(Ui.gap(this, 10));
        col.addView(pin2);
        col.addView(Ui.gap(this, 28));
        col.addView(Ui.tv(this, "Decoy PIN", 22, Ui.TXT, true));
        col.addView(Ui.gap(this, 4));
        col.addView(Ui.tv(this, "A different PIN. It opens a fake vault that only plays your decoy video.", 13, Ui.DIM, false));
        col.addView(Ui.gap(this, 12));
        dpin = field("Decoy PIN");
        dpin2 = field("Repeat decoy PIN");
        col.addView(dpin);
        col.addView(Ui.gap(this, 10));
        col.addView(dpin2);
        col.addView(Ui.gap(this, 28));
        col.addView(Ui.tv(this, "Permissions", 22, Ui.TXT, true));
        col.addView(Ui.gap(this, 4));
        col.addView(Ui.tv(this, "Camera lets the app take a photo after a wrong PIN. You can skip it.", 13, Ui.DIM, false));
        col.addView(Ui.gap(this, 12));
        col.addView(Ui.button(this, "Allow camera", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { requestPermissions(new String[]{Manifest.permission.CAMERA}, 5); }
        }));
        col.addView(Ui.gap(this, 10));
        col.addView(Ui.button(this, "Make UK Home my home app", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { askHome(); }
        }));
        col.addView(Ui.gap(this, 28));
        col.addView(Ui.button(this, "Finish setup", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { finishSetup(); }
        }));
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Ui.bg());
        f.addView(sv);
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

    private void askHome() {
        try {
            RoleManager rm = getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 6);
                return;
            }
        } catch (Throwable ignored) { }
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); } catch (Throwable t) {
            Toast.makeText(this, "Open Settings, Apps, Default apps, Home app", Toast.LENGTH_LONG).show();
        }
    }

    private void finishSetup() {
        String a = pin.getText().toString(), b = pin2.getText().toString();
        String c = dpin.getText().toString(), d = dpin2.getText().toString();
        if (a.length() < 4) { toast("PIN needs at least 4 digits"); return; }
        if (!a.equals(b)) { toast("The two PINs do not match"); return; }
        if (c.length() < 4) { toast("Decoy PIN needs at least 4 digits"); return; }
        if (!c.equals(d)) { toast("The two decoy PINs do not match"); return; }
        if (a.equals(c)) { toast("Decoy PIN must be different"); return; }
        Store.setPin(this, "pin", a);
        Store.setPin(this, "decoy", c);
        Toast.makeText(this, "Done. Touch and hold the clock with 3 fingers for 3 seconds to open the vault.", Toast.LENGTH_LONG).show();
        finish();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
