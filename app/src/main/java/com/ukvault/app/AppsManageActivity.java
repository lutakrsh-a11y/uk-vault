package com.ukvault.app;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Choose which apps are hidden from the home list and which need the PIN to open. */
public class AppsManageActivity extends Guard {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.header(this, "Hide and lock apps"));
        TextView note = Ui.tv(this, "Hide removes an app from the home list. Lock asks for your PIN before it opens. "
                + "Hidden apps are still installed.", 12, Ui.DIM, false);
        note.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), Ui.dp(this, 10));
        col.addView(note);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setBody(col);
        build();
    }

    private void build() {
        List<HomeActivity.AppItem> apps = HomeActivity.load(this, true);
        final Set<String> hid = Store.set(this, "hidden");
        final Set<String> lck = Store.set(this, "locked");
        for (final HomeActivity.AppItem a : apps) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
            TextView t = Ui.tv(this, a.label, 14, Ui.TXT, false);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(t, Ui.lp(this, 0, -2, 12, 0, 8, 0));
            ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1f;
            row.addView(chip("HIDE", hid.contains(a.pkg), "hidden", a.pkg));
            row.addView(chip("LOCK", lck.contains(a.pkg), "locked", a.pkg), Ui.lp(this, -2, -2, 8, 0, 0, 0));
            list.addView(row);
        }
    }

    private TextView chip(String name, boolean on, final String key, final String pkg) {
        final TextView t = Ui.tv(this, name, 11, Ui.TXT, false);
        t.setLetterSpacing(0.12f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        final boolean[] st = {on};
        paint(t, st[0]);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                st[0] = !st[0];
                Set<String> s = new HashSet<>(Store.set(AppsManageActivity.this, key));
                if (st[0]) s.add(pkg); else s.remove(pkg);
                Store.putSet(AppsManageActivity.this, key, s);
                paint(t, st[0]);
            }
        });
        Ui.press(t);
        return t;
    }

    private void paint(TextView t, boolean on) {
        t.setBackground(on ? Ui.accent(this, 12) : Ui.glass(this, 12, false));
        t.setTextColor(on ? Ui.BG0 : Ui.DIM);
    }
}
