package com.ukvault.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/** Private apps: apps that live and run only inside the vault. The normal phone does not have them installed. */
public class AppsActivity extends Guard {
    private static final int PICK_APK = 51;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private AlertDialog busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 40));
        col.addView(Ui.header(this, "Private apps"));
        col.addView(Ui.tv(this, "Apps here run only inside the vault. They are not installed on the normal phone, so they do not show "
                + "in the app drawer or in Settings, and the Play Store shows them as not installed.", 13, Ui.DIM, false));
        col.addView(Ui.gap(this, 18));

        if (Build.VERSION.SDK_INT >= 30 && !filesOk()) {
            col.addView(Ui.button(this, "Allow file access (needed once)", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Guard.holdLock = true;
                    try { BlackBoxCore.get().requestAllFilesAccess(AppsActivity.this); } catch (Throwable ignored) { }
                }
            }), Ui.lp(this, -1, -2, 0, 0, 0, 10));
        }
        col.addView(Ui.button(this, "Add an app from this phone", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { pickPhoneApp(); }
        }), Ui.lp(this, -1, -2, 0, 0, 0, 10));
        col.addView(Ui.button(this, "Install an APK file", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent p = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                p.addCategory(Intent.CATEGORY_OPENABLE);
                p.setType("application/vnd.android.package-archive");
                Guard.holdLock = true;
                try { startActivityForResult(p, PICK_APK); } catch (Throwable t) { toast("No file picker found"); }
            }
        }));
        col.addView(Ui.gap(this, 26));
        col.addView(Ui.label(this, "Apps in the vault"));
        col.addView(Ui.gap(this, 10));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setBody(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Session.unlocked && list != null) reload();
    }

    private boolean filesOk() {
        try { return BlackBoxCore.get().hasAllFilesAccess(); } catch (Throwable t) { return true; }
    }

    /** Reads the private apps off the main thread, then shows them. */
    private void reload() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                App.waitEngine();
                final List<Object[]> rows = new ArrayList<>();
                try {
                    PackageManager pm = getPackageManager();
                    for (ApplicationInfo ai : BlackBoxCore.get().getInstalledApplications(0, 0)) {
                        CharSequence label;
                        Drawable icon = null;
                        try { label = ai.loadLabel(pm); } catch (Throwable t) { label = ai.packageName; }
                        try { icon = ai.loadIcon(pm); } catch (Throwable ignored) { }
                        rows.add(new Object[]{ai.packageName, label.toString(), icon});
                    }
                } catch (Throwable ignored) { }
                Collections.sort(rows, new Comparator<Object[]>() {
                    @Override
                    public int compare(Object[] a, Object[] b) { return ((String) a[1]).compareToIgnoreCase((String) b[1]); }
                });
                ui.post(new Runnable() {
                    @Override
                    public void run() { show(rows); }
                });
            }
        }).start();
    }

    private void show(List<Object[]> rows) {
        if (isFinishing()) return;
        list.removeAllViews();
        if (rows.isEmpty()) {
            list.addView(Ui.tv(this, "No apps yet. Add one from this phone or install an APK file.", 13, Ui.FAINT, false));
            return;
        }
        list.addView(Ui.tv(this, "Tap to open. Touch and hold for more.", 11, Ui.FAINT, false), Ui.lp(this, -2, -2, 4, 0, 0, 10));
        for (Object[] r : rows) row((String) r[0], (String) r[1], (Drawable) r[2]);
    }

    private void row(final String pkg, final String label, Drawable icon) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(Ui.glass(this, 18, false));
        r.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        ImageView iv = new ImageView(this);
        if (icon != null) iv.setImageDrawable(icon);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        TextView t = Ui.tv(this, label, 15, Ui.TXT, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Ui.dp(this, 14);
        r.addView(t, tp);
        r.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { open(pkg, label); }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                String[] ops = {"Open", "Clear its data", "Remove from the vault"};
                new AlertDialog.Builder(AppsActivity.this).setTitle(label).setItems(ops, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) open(pkg, label);
                        else if (w == 1) confirm("Clear all data of " + label + "?", new Runnable() {
                            @Override
                            public void run() { work("Clearing...", new Job() { public String run() { BlackBoxCore.get().clearPackage(pkg, 0); return null; } }); }
                        });
                        else confirm("Remove " + label + " and its data from the vault?", new Runnable() {
                            @Override
                            public void run() { work("Removing...", new Job() { public String run() { BlackBoxCore.get().uninstallPackageAsUser(pkg, 0); return null; } }); }
                        });
                    }
                }).show();
                return true;
            }
        });
        Ui.press(r);
        list.addView(r, Ui.lp(this, -1, -2, 0, 0, 0, 10));
    }

    private void open(final String pkg, final String label) {
        toast("Opening " + label + "...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                App.waitEngine();
                boolean ok;
                try { ok = BlackBoxCore.get().launchApk(pkg, 0); } catch (Throwable t) { ok = false; }
                if (!ok) ui.post(new Runnable() {
                    @Override
                    public void run() { toast(label + " could not start inside the vault"); }
                });
            }
        }).start();
    }

    /** Lists apps on the normal phone. The chosen one is copied into the vault. */
    private void pickPhoneApp() {
        LauncherApps la = (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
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
        new AlertDialog.Builder(this).setTitle("Add which app?").setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int w) {
                LauncherActivityInfo ai = apps.get(w);
                copyIn(ai.getApplicationInfo(), ai.getLabel().toString());
            }
        }).show();
    }

    private void copyIn(final ApplicationInfo ai, final String label) {
        final boolean parts = ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0;
        work("Adding " + label + "...", new Job() {
            @Override
            public String run() throws Exception {
                File tmp = new File(getCacheDir(), "in.apk");
                copy(new FileInputStream(ai.sourceDir), tmp);
                InstallResult res = BlackBoxCore.get().installPackageAsUser(tmp, 0);
                tmp.delete();
                if (res == null || !res.success) return "Could not add " + label + (res != null && res.msg != null ? ": " + res.msg : "");
                return "";
            }

            @Override
            public void after(String err) {
                if (err != null && !err.isEmpty()) return;
                String msg = (parts
                        ? "Note: the Play Store gave this app in several parts, and only the main part could be copied. "
                        + "If it does not open inside the vault, remove it and use Install an APK file with a full APK instead.\n\n"
                        : "")
                        + "Remove the original from the normal phone now? Its data is not copied, so you sign in again inside the vault. "
                        + "After this, the Play Store shows it as not installed.";
                new AlertDialog.Builder(AppsActivity.this).setTitle(label + " is in the vault").setMessage(msg)
                        .setPositiveButton("Remove original", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                Guard.holdLock = true;
                                try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + ai.packageName))); } catch (Throwable ignored) { }
                            }
                        })
                        .setNegativeButton("Keep both", null).show();
            }
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK_APK || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        work("Installing in the vault...", new Job() {
            @Override
            public String run() throws Exception {
                File tmp = new File(getCacheDir(), "in.apk");
                copy(getContentResolver().openInputStream(uri), tmp);
                InstallResult r = BlackBoxCore.get().installPackageAsUser(tmp, 0);
                tmp.delete();
                if (r == null || !r.success) return "Install failed" + (r != null && r.msg != null ? ": " + r.msg : "");
                return "Installed in the vault";
            }
        });
    }

    private static void copy(InputStream in, File out) throws Exception {
        OutputStream o = new FileOutputStream(out);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        } finally {
            o.close();
            in.close();
        }
    }

    // ---------- small helpers ----------

    abstract static class Job {
        abstract String run() throws Exception;

        void after(String result) { }
    }

    /** Runs a slow job with a waiting box, then reports and refreshes the list. */
    private void work(String msg, final Job j) {
        busy = new AlertDialog.Builder(this).setMessage(msg).setCancelable(false).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                App.waitEngine();
                String r;
                try { r = j.run(); } catch (Throwable t) { r = "Something went wrong: " + t.getMessage(); }
                final String fr = r;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (busy != null) { try { busy.dismiss(); } catch (Throwable ignored) { } }
                        if (isFinishing()) return;
                        if (fr != null && !fr.isEmpty()) toast(fr);
                        reload();
                        j.after(fr);
                    }
                });
            }
        }).start();
    }

    private void confirm(String q, final Runnable yes) {
        new AlertDialog.Builder(this).setMessage(q)
                .setPositiveButton("Yes", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) { yes.run(); }
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
