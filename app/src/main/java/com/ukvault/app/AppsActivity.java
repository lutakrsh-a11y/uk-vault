package com.ukvault.app;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Private apps: a separate Android space where apps live apart from the normal phone. */
public class AppsActivity extends Guard {
    private static final int CREATE = 41;
    private LinearLayout list;
    private LauncherApps la;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (Store.bool(this, "rehide_due", false) && Space.user(this) != null) {
            Store.putBool(this, "rehide_due", false);
            send("rehide", null, false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Session.unlocked) return;
        build();
        checkPending();
    }

    private void build() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 40));
        col.addView(Ui.header(this, "Private apps"));
        final UserHandle u = Space.user(this);
        if (u == null) {
            col.addView(Ui.tv(this, "Make a private space", 22, Ui.TXT, true));
            col.addView(Ui.gap(this, 8));
            col.addView(Ui.tv(this, "Android makes a separate space on this phone. Apps you move there are cut off from the normal phone: "
                    + "they have their own data, and the normal Play Store shows them as not installed.\n\n"
                    + "Android will show a few setup screens. Accept them. Some phones call it a work profile.", 13, Ui.DIM, false));
            col.addView(Ui.gap(this, 20));
            col.addView(Ui.button(this, "Create private space", true, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Space.create(AppsActivity.this, CREATE); }
            }));
            done(col);
            return;
        }

        col.addView(Ui.button(this, "Move an app into the vault", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { pickApp(); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 10));
        col.addView(Ui.button(this, "Install an APK file", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { send("apk", null, true); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 10));
        col.addView(Ui.button(this, "Open Play Store in the vault", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { send("store", null, false); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 10));
        col.addView(Ui.button(this, "Hide all marked apps now", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { send("rehide", null, false); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 0));
        col.addView(Ui.gap(this, 26));
        col.addView(Ui.label(this, "Apps in the vault"));
        col.addView(Ui.gap(this, 10));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        fill(u);

        col.addView(Ui.gap(this, 30));
        col.addView(Ui.label(this, "Danger zone"));
        col.addView(Ui.gap(this, 10));
        col.addView(Ui.button(this, "Delete the private space", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.askPin(AppsActivity.this, "Enter PIN to delete every app in the vault", new Runnable() {
                    @Override
                    public void run() { send("remove", null, false); }
                });
            }
        }));
        done(col);
    }

    private void done(LinearLayout col) {
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setBody(sv);
    }

    /** Shows the apps that are in the space: visible ones from Android, hidden ones from our own notes. */
    private void fill(UserHandle u) {
        list.removeAllViews();
        Set<String> hidden = Store.set(this, "hid");
        Set<String> seen = new HashSet<>();
        List<LauncherActivityInfo> acts = new ArrayList<>();
        try { acts = la.getActivityList(null, u); } catch (Throwable ignored) { }
        for (LauncherActivityInfo ai : acts) {
            String p = ai.getComponentName().getPackageName();
            if (p.equals(getPackageName()) || !seen.add(p)) continue;
            row(p, ai.getLabel().toString(), ai.getIcon(0), hidden.contains(p));
        }
        for (String p : hidden) {
            if (seen.contains(p)) continue;
            row(p, Store.str(this, "lbl_" + p, p), cachedIcon(p), true);
        }
        if (list.getChildCount() == 0)
            list.addView(Ui.tv(this, "No apps yet. Move one in, install an APK, or use the vault Play Store.", 13, Ui.FAINT, false));
    }

    private void row(final String pkg, final String label, Drawable icon, final boolean isHidden) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(Ui.glass(this, 18, false));
        r.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        ImageView iv = new ImageView(this);
        if (icon != null) iv.setImageDrawable(icon);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.tv(this, label, 15, Ui.TXT, false));
        t.addView(Ui.tv(this, isHidden ? "Hidden" : "Visible in the work tab", 11, isHidden ? Ui.ACC : Ui.FAINT, false));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Ui.dp(this, 12);
        r.addView(t, tp);
        TextView open = Ui.button(this, "Open", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isHidden) Store.putBool(AppsActivity.this, "rehide_due", true);
                send("open", pkg, false);
            }
        });
        open.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        r.addView(open);
        final Drawable ic = icon;
        r.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                String[] ops = {isHidden ? "Show it in the work tab" : "Hide it", "Uninstall from the vault"};
                new AlertDialog.Builder(AppsActivity.this).setTitle(label).setItems(ops, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            if (!isHidden) remember(pkg, label, ic);
                            setHidden(pkg, !isHidden);
                        } else {
                            setHidden(pkg, false);
                            send("uninstall", pkg, true);
                        }
                    }
                }).show();
                return true;
            }
        });
        list.addView(r, Ui.lp(this, -1, -2, 0, 0, 0, 10));
        if (list.getChildCount() == 1)
            list.addView(Ui.tv(this, "Tip: touch and hold an app to hide it or uninstall it.", 11, Ui.FAINT, false), Ui.lp(this, -2, -2, 4, 0, 0, 10));
    }

    private void setHidden(String pkg, boolean h) {
        Set<String> s = new HashSet<>(Store.set(this, "hid"));
        if (h) s.add(pkg); else s.remove(pkg);
        Store.putSet(this, "hid", s);
        send(h ? "hide" : "show", pkg, false);
    }

    /** Keeps the name and icon, because Android stops showing hidden apps. */
    private void remember(String pkg, String label, Drawable d) {
        Store.putStr(this, "lbl_" + pkg, label);
        if (d == null) return;
        try {
            int s = Ui.dp(this, 48);
            Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, s, s);
            d.draw(c);
            File dir = new File(getFilesDir(), "icons");
            dir.mkdirs();
            FileOutputStream o = new FileOutputStream(new File(dir, pkg + ".png"));
            bm.compress(Bitmap.CompressFormat.PNG, 100, o);
            o.close();
        } catch (Throwable ignored) { }
    }

    private Drawable cachedIcon(String pkg) {
        File f = new File(new File(getFilesDir(), "icons"), pkg + ".png");
        if (!f.exists()) return null;
        Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath());
        return bm == null ? null : new BitmapDrawable(getResources(), bm);
    }

    /** Lists the apps on the normal phone, to choose one to move into the vault. */
    private void pickApp() {
        final List<LauncherActivityInfo> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (LauncherActivityInfo ai : la.getActivityList(null, Process.myUserHandle())) {
            String p = ai.getComponentName().getPackageName();
            if (!p.equals(getPackageName()) && seen.add(p)) apps.add(ai);
        }
        Collections.sort(apps, new Comparator<LauncherActivityInfo>() {
            @Override
            public int compare(LauncherActivityInfo a, LauncherActivityInfo b) {
                return a.getLabel().toString().compareToIgnoreCase(b.getLabel().toString());
            }
        });
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i).getLabel().toString();
        new AlertDialog.Builder(this).setTitle("Move which app?").setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int w) {
                LauncherActivityInfo ai = apps.get(w);
                String p = ai.getComponentName().getPackageName();
                remember(p, ai.getLabel().toString(), ai.getIcon(0));
                Store.putStr(AppsActivity.this, "pending", p);
                send("copy", p, true);
            }
        }).show();
    }

    /** After a copy lands in the vault, offers to remove the original from the normal phone. */
    private void checkPending() {
        final String p = Store.str(this, "pending", "");
        UserHandle u = Space.user(this);
        if (p.isEmpty() || u == null) return;
        boolean there;
        try { there = !la.getActivityList(p, u).isEmpty(); } catch (Throwable t) { there = false; }
        if (!there) return;
        Store.putStr(this, "pending", "");
        final String label = Store.str(this, "lbl_" + p, p);
        new AlertDialog.Builder(this).setTitle(label + " is in the vault")
                .setMessage("Remove the original from the normal phone now? Its data is not copied, so you will sign in again inside the vault. "
                        + "After this, the normal Play Store shows it as not installed.")
                .setPositiveButton("Remove original", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Guard.holdLock = true;
                        try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + p))); } catch (Throwable ignored) { }
                    }
                })
                .setNegativeButton("Keep both", null)
                .show();
    }

    /** Sends an order to the copy of this app that runs inside the space. */
    private void send(String cmd, String pkg, boolean hold) {
        Intent i = new Intent(Space.CMD);
        i.putExtra("cmd", cmd);
        if (pkg != null) i.putExtra("pkg", pkg);
        i.putExtra("token", Space.token(this));
        // Leaving for another app should lock the vault; quick orders should not.
        Guard.holdLock = hold || !("open".equals(cmd) || "store".equals(cmd));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "The private space is not ready. Open this screen again in a moment.", Toast.LENGTH_LONG).show();
        }
        if (!"open".equals(cmd) && !"store".equals(cmd))
            getWindow().getDecorView().postDelayed(new Runnable() {
                @Override
                public void run() { if (!isFinishing() && Session.unlocked) build(); }
            }, 900);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == CREATE) {
            Toast.makeText(this, res == RESULT_OK ? "Private space is ready" : "Private space was not created", Toast.LENGTH_LONG).show();
        }
    }
}
