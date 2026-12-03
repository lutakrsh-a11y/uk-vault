package com.ukvault.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.CrossProfileApps;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.PersistableBundle;
import android.os.UserHandle;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The private space: an Android work profile owned by this app. Apps inside it are separate from the normal phone. */
final class Space {
    static final String CMD = "com.ukvault.app.SPACE_CMD";

    private Space() { }

    static ComponentName admin(Context c) { return new ComponentName(c, Admin.class); }

    static DevicePolicyManager dpm(Context c) { return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE); }

    /** True when this copy of the app runs inside the private space. */
    static boolean inside(Context c) {
        try { return dpm(c).isProfileOwnerApp(c.getPackageName()); } catch (Throwable t) { return false; }
    }

    /** The private space, seen from the normal phone. Null when it does not exist. */
    static UserHandle user(Context c) {
        try {
            List<UserHandle> l = c.getSystemService(CrossProfileApps.class).getTargetUserProfiles();
            return l.isEmpty() ? null : l.get(0);
        } catch (Throwable t) {
            return null;
        }
    }

    static String token(Context c) {
        String t = Store.str(c, "space_token", "");
        if (t.isEmpty()) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            t = sb.toString();
            Store.putStr(c, "space_token", t);
        }
        return t;
    }

    /** Starts Android's own screens that create the private space. */
    static void create(Activity a, int req) {
        Intent i = new Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE);
        i.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, admin(a));
        PersistableBundle b = new PersistableBundle();
        b.putString("token", token(a));
        i.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE, b);
        try {
            Guard.holdLock = true;
            a.startActivityForResult(i, req);
        } catch (Throwable t) {
            Toast.makeText(a, "This phone does not allow a private space", Toast.LENGTH_LONG).show();
        }
    }

    /** Runs inside the new space once Android has made it. Safe to run more than once. */
    static void setup(Context c, PersistableBundle extras) {
        if (!inside(c)) return;
        if (extras != null && extras.getString("token") != null) Store.putStr(c, "space_token", extras.getString("token"));
        DevicePolicyManager d = dpm(c);
        ComponentName a = admin(c);
        try { d.setProfileName(a, "UK Vault"); } catch (Throwable ignored) { }
        try {
            IntentFilter f = new IntentFilter(CMD);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            d.addCrossProfileIntentFilter(a, f, DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED);
        } catch (Throwable ignored) { }
        try { d.enableSystemApp(a, "com.android.vending"); } catch (Throwable ignored) { }
        try { d.setProfileEnabled(a); } catch (Throwable ignored) { }
        PackageManager pm = c.getPackageManager();
        for (String n : new String[]{"com.ukvault.app.Launcher", ClockWidget.class.getName()}) {
            try {
                pm.setComponentEnabledSetting(new ComponentName(c, n), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            } catch (Throwable ignored) { }
        }
    }

    // ---------- Inside the space ----------

    static void hidden(Context c, String pkg, boolean h) {
        try { dpm(c).setApplicationHidden(admin(c), pkg, h); } catch (Throwable ignored) { }
    }

    /** Hides again every app the user marked as hidden. */
    static void rehide(Context c) {
        for (String p : Store.set(c, "hide")) hidden(c, p, true);
    }

    static void markHidden(Context c, String pkg, boolean h) {
        Set<String> s = new HashSet<>(Store.set(c, "hide"));
        if (h) s.add(pkg); else s.remove(pkg);
        Store.putSet(c, "hide", s);
        hidden(c, pkg, h);
    }

    /** Copies an app from the normal phone into the space. Returns null when started, or an error message. */
    static String copyIn(Context c, String pkg) {
        try {
            if (dpm(c).installExistingPackage(admin(c), pkg)) return "";
        } catch (Throwable ignored) { }
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES);
            String[] splits = ai.splitSourceDirs == null ? new String[0] : ai.splitSourceDirs;
            File[] files = new File[splits.length + 1];
            files[0] = new File(ai.sourceDir);
            for (int i = 0; i < splits.length; i++) files[i + 1] = new File(splits[i]);
            InputStream[] ins = new InputStream[files.length];
            long[] sizes = new long[files.length];
            for (int i = 0; i < files.length; i++) { ins[i] = new FileInputStream(files[i]); sizes[i] = files[i].length(); }
            install(c, pkg, ins, sizes);
            return null;
        } catch (Throwable t) {
            return "Could not copy this app: " + t.getMessage();
        }
    }

    /** Writes one or more APK parts into a PackageInstaller session and commits it. */
    static void install(Context c, String pkg, InputStream[] parts, long[] sizes) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (pkg != null) sp.setAppPackageName(pkg);
        int id = pi.createSession(sp);
        PackageInstaller.Session s = pi.openSession(id);
        try {
            byte[] buf = new byte[1 << 16];
            for (int i = 0; i < parts.length; i++) {
                OutputStream o = s.openWrite("part" + i + ".apk", 0, sizes[i]);
                int n;
                while ((n = parts[i].read(buf)) > 0) o.write(buf, 0, n);
                s.fsync(o);
                o.close();
                parts[i].close();
            }
            Intent back = new Intent(c, SpaceActivity.class).setAction(SpaceActivity.DONE).putExtra("token", Store.str(c, "space_token", ""));
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getActivity(c, id, back, fl).getIntentSender());
        } catch (Exception e) {
            s.abandon();
            throw e;
        } finally {
            s.close();
        }
    }
}
